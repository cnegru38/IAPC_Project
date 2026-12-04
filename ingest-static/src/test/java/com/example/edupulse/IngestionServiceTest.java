package com.example.edupulse;

import com.example.edupulse.rag.config.data.ChunkingProperties;
import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.exception.DocumentConflictException;
import com.example.edupulse.rag.config.exception.PdfReadException;
import com.example.edupulse.rag.config.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IngestionServiceTest {

    private static final Path PDF = Path.of("src/main/resources/edupulse/files/pdf1.pdf");

    private final VectorStore vectorStore = mock(VectorStore.class);
    private final DocumentRegistry registry = mock(DocumentRegistry.class);
    private final ChunkDocumentFactory factory = new ChunkDocumentFactory();

    private final IngestionService service = new IngestionService(
            new PdfExtractor(), new TextCleaner(),
            new Chunker(new ChunkingProperties(400, 1)),
            factory, vectorStore, registry);

    @Test
    void firstIngestStoresChunksAndRecordsDocument() throws Exception {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.empty());

        IngestResult result = service.ingest(PDF);

        assertEquals(IngestStatus.INGESTED, result.status());
        assertTrue(result.chunks() > 0);
        verify(vectorStore).add(anyList());
        verify(registry).save("pdf1", 1, factory.checksum(Files.readAllBytes(PDF)), "pdf1.pdf");
    }

    @Test
    void unchangedFileIsSkippedWithoutEmbedding() throws Exception {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.of(factory.checksum(Files.readAllBytes(PDF))));

        IngestResult result = service.ingest(PDF);

        assertEquals(IngestStatus.SKIPPED_UNCHANGED, result.status());
        verify(vectorStore, never()).add(anyList());
        verify(registry, never()).save(any(), anyInt(), any(), any());
    }

    @Test
    void changedFileReplacesOldChunks() {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.of("old-checksum"));

        IngestResult result = service.ingest(PDF);

        assertEquals(IngestStatus.UPDATED, result.status());
        assertTrue(result.chunks() > 0);
        InOrder order = inOrder(registry, vectorStore);
        order.verify(registry).deleteChunks("pdf1");
        order.verify(vectorStore).add(anyList());
        order.verify(registry).save(eq("pdf1"), eq(1), any(), eq("pdf1.pdf"));
    }

    @ParameterizedTest
    @CsvSource({"pdf1,12", "pdf2,11", "pdf3,11"})
    void updateStoresExpectedNumberOfChunks(String docId, int expected) {
        Path pdf = Path.of("src/main/resources/edupulse/files/" + docId + ".pdf");
        when(registry.findChecksum(docId)).thenReturn(Optional.of("old-checksum"));

        IngestResult result = service.ingest(pdf);

        ArgumentCaptor<List<Document>> stored = ArgumentCaptor.captor();
        verify(vectorStore).add(stored.capture());

        assertEquals(IngestStatus.UPDATED, result.status());
        assertEquals(expected, result.chunks());
        assertEquals(expected, stored.getValue().size());

        List<String> indexes = stored.getValue().stream()
                .map(d -> String.valueOf(d.getMetadata().get("chunk_index")))
                .toList();
        List<String> expectedIndexes = IntStream.range(0, expected)
                .mapToObj(String::valueOf)
                .toList();
        assertEquals(expectedIndexes, indexes);
    }

    @Test
    void documentIsLockedBeforeChecksumIsRead() {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.empty());

        service.ingest(PDF);

        InOrder order = inOrder(registry);
        order.verify(registry).lock("pdf1");
        order.verify(registry).findChecksum("pdf1");
    }

    @Test
    void pdfWithoutTextKeepsPreviousVersion() {
        Chunker empty = mock(Chunker.class);
        when(empty.chunk(anyList())).thenReturn(List.of());
        IngestionService svc = new IngestionService(
                new PdfExtractor(), new TextCleaner(), empty, factory, vectorStore, registry);
        when(registry.findChecksum("pdf1")).thenReturn(Optional.of("old-checksum"));

        assertThrows(PdfReadException.class, () -> svc.ingest(PDF));
        verify(registry, never()).deleteChunks(any());
        verify(vectorStore, never()).add(anyList());
    }

    @Test
    void fileWithSameStemButOtherSourceIsRejected() {
        when(registry.findSource("pdf1")).thenReturn(Optional.of("pdf1.PDF"));

        assertThrows(DocumentConflictException.class, () -> service.ingest(PDF));
        verify(registry, never()).deleteChunks(any());
    }
}

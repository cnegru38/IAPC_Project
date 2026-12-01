package com.example.edupulse;

import com.example.edupulse.rag.config.data.ChunkingProperties;
import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
        verify(registry).save("pdf1", 1, factory.checksum(PDF), "pdf1.pdf");
    }

    @Test
    void unchangedFileIsSkippedWithoutEmbedding() throws Exception {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.of(factory.checksum(PDF)));

        IngestResult result = service.ingest(PDF);

        assertEquals(IngestStatus.SKIPPED_UNCHANGED, result.status());
        verify(vectorStore, never()).add(anyList());
        verify(registry, never()).save(any(), anyInt(), any(), any());
    }

    @Test
    void changedFileIsRejectedAndStoresNothing() {
        when(registry.findChecksum("pdf1")).thenReturn(Optional.of("old-checksum"));

        IngestResult result = service.ingest(PDF);

        assertEquals(IngestStatus.REJECTED_CHANGED, result.status());
        verify(vectorStore, never()).add(anyList());
        verify(registry, never()).save(any(), anyInt(), any(), any());
    }
}

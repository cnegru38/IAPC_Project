package com.example.edupulse;

import com.example.edupulse.rag.config.data.Chunk;
import com.example.edupulse.rag.config.data.ChunkingProperties;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.service.Chunker;
import com.example.edupulse.rag.config.service.ChunkDocumentFactory;
import com.example.edupulse.rag.config.service.PdfExtractor;
import com.example.edupulse.rag.config.service.TextCleaner;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CDFTest {

    private static final Path DIR = Path.of("src/main/resources/edupulse/files");
    private final ChunkDocumentFactory factory = new ChunkDocumentFactory();

    private List<Chunk> chunksOf(Path pdf) {
        List<PdfPage> pages = new PdfExtractor().extract(pdf).stream()
                .map(p -> new PdfPage(p.number(), new TextCleaner().clean(p.text())))
                .toList();
        return new Chunker(new ChunkingProperties(400, 1)).chunk(pages);
    }

    @Test
    void docIdIsDerivedFromFileName() {
        assertEquals("pdf1", factory.docId(Path.of("pdf1.pdf")));
    }

    @Test
    void checksumIsStableAndFileSpecific() throws Exception {
        String a1 = factory.checksum(Files.readAllBytes(DIR.resolve("pdf1.pdf")));
        String a2 = factory.checksum(Files.readAllBytes(DIR.resolve("pdf1.pdf")));
        String b = factory.checksum(Files.readAllBytes(DIR.resolve("pdf2.pdf")));
        assertEquals(64, a1.length());
        assertEquals(a1, a2);
        assertNotEquals(a1, b);
    }

    @Test
    void everyChunkCarriesTheFullMetadataSchema() throws Exception {
        Path pdf = DIR.resolve("pdf3.pdf");
        String checksum = factory.checksum(Files.readAllBytes(pdf));
        List<Chunk> chunks = chunksOf(pdf);
        List<Document> docs = factory.toDocuments(pdf, 1, checksum, chunks);

        assertEquals(chunks.size(), docs.size());
        for (int i = 0; i < docs.size(); i++) {
            var meta = docs.get(i).getMetadata();
            assertEquals(Set.of("doc_id", "version", "source", "page", "chunk_index", "checksum"), meta.keySet());
            assertEquals("pdf3", meta.get("doc_id"));
            assertEquals(1, meta.get("version"));
            assertEquals("pdf3.pdf", meta.get("source"));
            assertEquals(chunks.get(i).startPage(), meta.get("page"));
            assertEquals(i, meta.get("chunk_index"));
            assertEquals(checksum, meta.get("checksum"));
        }
    }

    @Test
    void chunkIdsAreUniqueDeterministicAndVersionAware() throws Exception {
        Path pdf = DIR.resolve("pdf1.pdf");
        List<Chunk> chunks = chunksOf(pdf);
        String checksum = factory.checksum(Files.readAllBytes(pdf));

        List<Document> first = factory.toDocuments(pdf, 1, checksum, chunks);
        List<Document> again = factory.toDocuments(pdf, 1, checksum, chunks);
        List<Document> v2 = factory.toDocuments(pdf, 2, checksum, chunks);

        Set<String> ids = new HashSet<>();
        first.forEach(d -> ids.add(d.getId()));
        assertEquals(first.size(), ids.size());
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i).getId(), again.get(i).getId());
            assertNotEquals(first.get(i).getId(), v2.get(i).getId());
        }
    }
}
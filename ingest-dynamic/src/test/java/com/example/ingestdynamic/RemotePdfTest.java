package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.data.Chunk;
import com.example.ingestdynamic.rag.config.data.ChunkingProperties;
import com.example.ingestdynamic.rag.config.data.PdfPage;
import com.example.ingestdynamic.rag.config.service.Chunker;
import com.example.ingestdynamic.rag.config.service.PdfExtractor;
import com.example.ingestdynamic.rag.config.service.TextCleaner;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RemotePdfTest {

    private final PdfExtractor extractor = new PdfExtractor();
    private final TextCleaner cleaner = new TextCleaner();
    private final Chunker chunker = new Chunker(new ChunkingProperties(400, 1));

    private List<Chunk> chunksOfSample() throws Exception {
        byte[] bytes = getClass().getResourceAsStream("/samples/ho-32-w.pdf").readAllBytes();
        List<PdfPage> pages = extractor.extract(bytes).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
        return chunker.chunk(pages);
    }

    @Test
    void pdfProducesExpectedChunks() throws Exception {
        List<Chunk> chunks = chunksOfSample();

        assertEquals(134, chunks.size());
        assertEquals(11, chunks.stream().mapToInt(Chunk::startPage).max().orElse(0));
        assertTrue(chunks.stream().noneMatch(c -> c.text().isBlank()));
    }

    @Test
    void remotePdfProducesTextChunksOnSeveralPages() throws Exception {
        List<Chunk> chunks = chunksOfSample();

        assertFalse(chunks.isEmpty());
        assertTrue(chunks.stream().map(Chunk::startPage).distinct().count() > 3);
        assertTrue(chunks.stream().allMatch(c -> !c.text().isBlank()));
    }
}

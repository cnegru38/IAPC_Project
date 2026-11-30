package com.example.edupulse;

import com.example.edupulse.rag.config.data.Chunk;
import com.example.edupulse.rag.config.data.ChunkingProperties;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.service.Chunker;
import com.example.edupulse.rag.config.service.PdfExtractor;
import com.example.edupulse.rag.config.service.TextCleaner;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChunkerTest {

    private static final Path DIR = Path.of("src/main/resources/edupulse/files");
    private final PdfExtractor extractor = new PdfExtractor();
    private final TextCleaner cleaner = new TextCleaner();

    private List<PdfPage> cleanedPages(String file) {
        return extractor.extract(DIR.resolve(file)).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
    }

    private List<Chunk> chunks(String file, int size, int overlap) {
        return new Chunker(new ChunkingProperties(size, overlap)).chunk(cleanedPages(file));
    }

    @Test
    void samplePdfsGiveAtLeastTwentyChunks() {
        int total = chunks("pdf1.pdf", 400, 1).size()
                + chunks("pdf2.pdf", 400, 1).size()
                + chunks("pdf3.pdf", 400, 1).size();
        assertTrue(total >= 20, "total chunks: " + total);
    }

    @Test
    void chunksRespectSizeAndAreNeverBlank() {
        for (String f : List.of("pdf1.pdf", "pdf2.pdf", "pdf3.pdf")) {
            for (Chunk c : chunks(f, 400, 1)) {
                assertFalse(c.text().isBlank());
                assertTrue(c.text().length() <= 400, f + " chunk " + c.index() + ": " + c.text().length());
                assertEquals(c.text().strip(), c.text());
            }
        }
    }

    @Test
    void indexesAreSequentialFromZero() {
        List<Chunk> cs = chunks("pdf2.pdf", 400, 1);
        for (int i = 0; i < cs.size(); i++) assertEquals(i, cs.get(i).index());
    }

    @Test
    void startPageIsRecorded() {
        assertTrue(chunks("pdf1.pdf", 400, 1).stream().anyMatch(c -> c.startPage() == 2));
        assertTrue(chunks("pdf3.pdf", 400, 1).stream().anyMatch(c -> c.startPage() == 2));
    }

    @Test
    void carrotRowStaysInOneChunk() {
        assertTrue(chunks("pdf3.pdf", 400, 1).stream()
                .anyMatch(c -> c.text().contains("Bolero") && c.text().contains("pests and blight.")));
    }

    @Test
    void overlapSettingChangesChunkCount() {
        assertTrue(chunks("pdf1.pdf", 400, 0).size() < chunks("pdf1.pdf", 400, 1).size());
    }

    @Test
    void sentenceIsNotSplitByPageBreak() {
        assertTrue(chunks("pdf1.pdf", 400, 1).stream().anyMatch(
                c -> c.text().contains("personal preference for\nhow firm or ripe")));
    }
}
package com.example.edupulse.debug;

import com.example.edupulse.rag.config.data.Chunk;
import com.example.edupulse.rag.config.data.ChunkingProperties;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.service.Chunker;
import com.example.edupulse.rag.config.service.PdfExtractor;
import com.example.edupulse.rag.config.service.TextCleaner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public class VisualizeChunkCount {

    private static final int TARGET = 20;
    private static final int BAR_WIDTH = 30;
    private static final int[][] CONFIGS = {{300, 1}, {400, 0}, {400, 1}, {500, 1}};  // {chunkSize, overlapSentences}
    private static final int[] USED = {400, 1};                                        // the setting in application.yaml

    private static Path defaultDir() {
        Path fromModule = Path.of("src/main/resources/edupulse/files");
        return Files.isDirectory(fromModule) ? fromModule : Path.of("ingest-static").resolve(fromModule);
    }

    public static void main(String[] args) throws IOException {
        Path dir = args.length > 0 ? Path.of(args[0]) : defaultDir();
        PdfExtractor extractor = new PdfExtractor();
        TextCleaner cleaner = new TextCleaner();

        List<Path> pdfs;
        try (Stream<Path> files = Files.list(dir)) {
            pdfs = files.filter(p -> p.toString().toLowerCase().endsWith(".pdf")).sorted().toList();
        }
        Map<Path, List<PdfPage>> pages = new LinkedHashMap<>();
        for (Path pdf : pdfs) {
            pages.put(pdf, extractor.extract(pdf).stream()
                    .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                    .toList());
        }

        // 1. chunk counts per configuration
        for (int[] cfg : CONFIGS) {
            Chunker chunker = new Chunker(new ChunkingProperties(cfg[0], cfg[1]));
            System.out.printf("%nchunk-size=%d  overlap-sentences=%d%n", cfg[0], cfg[1]);
            int total = 0;
            for (var entry : pages.entrySet()) {
                int n = chunker.chunk(entry.getValue()).size();
                total += n;
                System.out.printf("  %-12s %3d  %s%n", entry.getKey().getFileName(), n, "█".repeat(n));
            }
            System.out.printf("  %-12s %3d  %s (target >= %d)%n",
                    "TOTAL", total, total >= TARGET ? "OK" : "TOO FEW", TARGET);
        }

        // 2. chunk lengths for the configuration actually used
        int size = USED[0];
        Chunker used = new Chunker(new ChunkingProperties(size, USED[1]));
        System.out.printf("%n== chunk lengths at chunk-size=%d, overlap-sentences=%d ==%n", size, USED[1]);
        for (var entry : pages.entrySet()) {
            System.out.println(entry.getKey().getFileName());
            for (Chunk c : used.chunk(entry.getValue())) {
                int filled = Math.min(BAR_WIDTH, c.text().length() * BAR_WIDTH / size);
                System.out.printf("  #%02d p%d %4d |%s%s|%n", c.index(), c.startPage(), c.text().length(),
                        "█".repeat(filled), "░".repeat(BAR_WIDTH - filled));
            }
        }
    }
}
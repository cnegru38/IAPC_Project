package com.example.edupulse.rag.config.controllers;

import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.service.IngestionService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/ingest")
public class IngestionController {

    private final IngestionService service;
    private final Path filesDir;

    public IngestionController(IngestionService service,
                               @Value("${ingest.static.files-dir}") Path filesDir) {
        this.service = service;
        this.filesDir = filesDir;
    }

    /** GET /api/ingest/pdf1.pdf : the stored chunks of one file */
    @GetMapping("/{fileName}")
    public List<Map<String, Object>> chunks(@PathVariable String fileName) {
        List<Map<String, Object>> chunks = service.chunksOf(fileName);
        if (chunks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not ingested: " + fileName);
        }
        return chunks;
    }

    /** POST /api/ingest/pdf1.pdf */
    @PostMapping("/{fileName}")
    public ResponseEntity<IngestResult> ingestOne(@PathVariable String fileName) {
        IngestResult result = service.ingest(resolve(fileName));
        HttpStatus status = result.status() == IngestStatus.REJECTED_CHANGED
                ? HttpStatus.CONFLICT
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(result);
    }

    /** POST /api/ingest : every PDF in the files folder */
    @PostMapping
    public Map<String, IngestResult> ingestAll() throws IOException {
        Map<String, IngestResult> results = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(filesDir)) {
            files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf"))
                    .sorted()
                    .forEach(f -> results.put(f.getFileName().toString(), service.ingest(f)));
        }
        return results;
    }

    private Path resolve(String fileName) {
        Path pdf = filesDir.resolve(fileName).normalize();
        if (!filesDir.normalize().equals(pdf.getParent()) || !Files.isRegularFile(pdf)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such file: " + fileName);
        }
        return pdf;
    }
}

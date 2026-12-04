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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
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
    private final byte[] apiKey;

    public IngestionController(IngestionService service,
                               @Value("${ingest.static.files-dir}") Path filesDir,
                               @Value("${ingest.static.api-key}") String apiKey) {
        this.service = service;
        this.filesDir = filesDir;
        this.apiKey = apiKey.getBytes(StandardCharsets.UTF_8);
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

    /** POST /api/ingest/pdf1.pdf : ingest one singular PDF */
    @PostMapping("/{fileName}")
    public IngestResult ingestOne(@PathVariable String fileName,
                                  @RequestHeader(value = "X-Api-Key", required = false) String key) {
        requireKey(key);
        return service.ingest(resolve(fileName));
    }

    /** POST /api/ingest : ingest every PDF in the files folder */
    @PostMapping
    public Map<String, IngestResult> ingestAll(
            @RequestHeader(value = "X-Api-Key", required = false) String key) throws IOException {
        requireKey(key);
        Map<String, IngestResult> results = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(filesDir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".pdf"))
                    .sorted()
                    .forEach(f -> results.put(f.getFileName().toString(), service.ingest(f)));
        }
        return results;
    }

    private void requireKey(String provided) {
        byte[] given = provided == null ? new byte[0] : provided.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(apiKey, given)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or wrong X-Api-Key");
        }
    }

    private Path resolve(String fileName) {
        Path pdf = filesDir.resolve(fileName).normalize();
        if (!fileName.endsWith(".pdf")
                || !filesDir.normalize().equals(pdf.getParent())
                || !Files.isRegularFile(pdf)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such file: " + fileName);
        }
        return pdf;
    }
}

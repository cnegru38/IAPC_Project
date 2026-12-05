package com.example.ingestdynamic.rag.config.controllers;

import com.example.ingestdynamic.rag.config.data.IngestResult;
import com.example.ingestdynamic.rag.config.data.IngestStatus;
import com.example.ingestdynamic.rag.config.data.SearchHit;
import com.example.ingestdynamic.rag.config.service.IngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dynamic")
public class IngestionController {

    public record IngestRequest(String url) {}

    private final IngestionService service;
    private final String apiKey;

    private static final Logger log = LoggerFactory.getLogger(IngestionController.class);
    private static final int MAX_BATCH = 20;

    public record BatchRequest(List<String> urls) {}

    public IngestionController(IngestionService service, @Value("${ingest.dynamic.api-key}") String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("ingest.dynamic.api-key must not be blank");
        }
        this.service = service;
        this.apiKey = apiKey;
    }

    @PostMapping
    public IngestResult ingest(@RequestHeader(value = "X-Api-Key", required = false) String key,
                               @RequestBody IngestRequest request) {
        requireKey(key);
        if (request == null || request.url() == null || request.url().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "url is required");
        }
        return service.ingest(request.url().trim());
    }

    @PostMapping("/batch")
    public Map<String, IngestResult> ingestBatch(@RequestHeader(value = "X-Api-Key", required = false) String key,
                                                 @RequestBody BatchRequest request) {
        requireKey(key);
        if (request == null || request.urls() == null || request.urls().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "urls is required");
        }
        if (request.urls().size() > MAX_BATCH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most " + MAX_BATCH + " urls per request");
        }

        Map<String, IngestResult> results = new LinkedHashMap<>();
        for (String raw : request.urls()) {
            String url = raw == null ? "" : raw.trim();
            try {
                results.put(url, service.ingest(url));
            } catch (RuntimeException e) {
                log.warn("Ingest failed for '{}': {}", url, e.toString());
                results.put(url, new IngestResult(IngestStatus.FAILED, 0));
            }
        }
        return results;
    }

    @GetMapping("/search")
    public List<SearchHit> search(@RequestHeader(value = "X-Api-Key", required = false) String key,
                                  @RequestParam("q") String q,
                                  @RequestParam(defaultValue = "5") int topK,
                                  @RequestParam(required = false) Integer version) {
        requireKey(key);
        if (q.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q is required");
        }
        return service.search(q.trim(), Math.max(1, Math.min(topK, 20)), version);
    }

    @GetMapping("/chunks")
    public List<Map<String, Object>> chunks(@RequestHeader(value = "X-Api-Key", required = false) String key,
                                            @RequestParam String url,
                                            @RequestParam(required = false) Integer version) {
        requireKey(key);
        List<Map<String, Object>> chunks = service.chunksOf(url.trim(), version);
        if (chunks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nothing ingested for " + url);
        }
        return chunks;
    }

    private void requireKey(String key) {
        if (key == null || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or wrong X-Api-Key");
        }
    }
}

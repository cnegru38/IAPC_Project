package com.example.retrievalpre.controller;

import com.example.retrievalpre.filter.MetadataFilterService;
import com.example.retrievalpre.filter.InvalidMetadataFilterException;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;

@RestController
@RequestMapping("/api/retrieval-pre")
public class RetrievalController {
    private static final Logger LOG = LoggerFactory.getLogger(RetrievalController.class);
    private final MetadataFilterService filters;
    private final VectorStore store;
    private final int topN;

    public RetrievalController(MetadataFilterService filters, VectorStore store,
                               @Value("${app.top-n:20}") int topN) {
        this.filters = filters;
        this.store = store;
        this.topN = topN;
    }

    public record Hit(String id, String text, Map<String,Object> metadata, Double similarity) {}

    @GetMapping("/search")
    public Map<String,Object> search(@RequestParam String query,
                                     @RequestParam(required=false) String filter) {
        var expression = filters.parse(filter);
        if (query.isBlank()) throw new IllegalArgumentException("Query must not be blank");
        var builder = SearchRequest.builder().query(query).topK(topN).similarityThreshold(0.0);
        if (expression != null) builder.filterExpression(expression);
        var hits = store.similaritySearch(builder.build()).stream()
                .map(d -> new Hit(d.getId(), d.getText(), d.getMetadata(), d.getScore())).toList();
        LOG.info("Retrieved {} chunks, filtered={}", hits.size(), expression != null);
        return Map.of("query", query, "filtered", expression != null,
                "retrievedCount", hits.size(), "candidates", hits);
    }

    @ExceptionHandler(InvalidMetadataFilterException.class)
    public ResponseEntity<Map<String,Object>> badFilter(InvalidMetadataFilterException ex) {
        LOG.warn("Rejected metadata filter: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(Map.of("status", 400,
                "error", "Invalid metadata filter", "message", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String,Object>> badQuery(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("status",400,"message",ex.getMessage()));
    }
}

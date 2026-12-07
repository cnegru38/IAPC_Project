package com.example.retrievalpre.controller;

import com.example.retrievalpre.filter.MetadataFilterService;
import com.example.retrievalpre.filter.InvalidMetadataFilterException;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import com.example.retrievalpre.QueryNormalizationService;

@RestController
@RequestMapping("/api/retrieval-pre")
public class RetrievalController {
    private static final Logger LOG = LoggerFactory.getLogger(RetrievalController.class);
    private final MetadataFilterService filters;
    private final VectorStore store;
    private final int topN;
    private final QueryNormalizationService normalizationService;

    public RetrievalController(
            MetadataFilterService filters,
            VectorStore store,
            QueryNormalizationService normalizationService,
            @Value("${app.top-n:20}") int topN) {

        this.filters = filters;
        this.store = store;
        this.normalizationService = normalizationService;
        this.topN = topN;
    }

    public record Hit(String id, String text, Map<String, Object> metadata, Double similarity) {
    }

    @GetMapping("/search")
    public Map<String, Object> search(
            @RequestParam String query,
            @RequestParam(required = false) String filter) {

        var expression = filters.parse(filter);

        String normalizedQuery =
                normalizationService.normalize(query);

        if (normalizedQuery.isBlank()) {
            throw new IllegalArgumentException(
                    "Query must not be blank after normalization"
            );
        }

        var builder = SearchRequest.builder()
                .query(normalizedQuery)
                .topK(topN)
                .similarityThreshold(0.0);

        if (expression != null) {
            builder.filterExpression(expression);
        }

        var hits = store.similaritySearch(builder.build())
                .stream()
                .map(d -> new Hit(
                        d.getId(),
                        d.getText(),
                        d.getMetadata(),
                        d.getScore()))
                .toList();

        LOG.info("Retrieved {} chunks, filtered={}",
                hits.size(), expression != null);

        return Map.of(
                "query", query,
                "normalizedQuery", normalizedQuery,
                "filtered", expression != null,
                "retrievedCount", hits.size(),
                "candidates", hits
        );
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badQuery(
            IllegalArgumentException ex) {

        LOG.warn("Invalid query: {}", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "error", "Invalid query",
                        "status", 400,
                        "message", ex.getMessage()
                ));
    }
}

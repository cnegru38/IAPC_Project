package com.example.retrievalpost.model;

import java.util.Map;

public record Candidate(
        String id,
        String text,
        Map<String, Object> metadata,
        Double similarity
) {
}
package com.example.retrievalpost.model;

import java.util.List;

public record PreRetrievalResponse(
        String query,
        String normalizedQuery,
        boolean filtered,
        int retrievedCount,
        List<Candidate> candidates
) {
}
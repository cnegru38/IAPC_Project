package com.example.retrievalpost.model;

import java.util.List;

public record RerankResult(
        List<Candidate> baselineCandidates,
        List<RankedCandidate> candidates,
        boolean rerankingApplied,
        boolean fallbackUsed,
        String modelVersion,
        long rerankingLatencyMs
) {
}
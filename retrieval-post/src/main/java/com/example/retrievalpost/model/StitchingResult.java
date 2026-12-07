package com.example.retrievalpost.model;

import java.util.List;

public record StitchingResult(
        List<StitchedContext> contexts,
        int tokenCount,
        int tokenBudget,
        String countingMethod,
        int skippedAnchors,
        String text
) {
}
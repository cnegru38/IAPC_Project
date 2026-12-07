package com.example.retrievalpost.model;

import java.util.List;

public record StitchedContext(
        String docId,
        String source,
        String version,
        int selectedChunkIndex,
        List<Integer> stitchedChunkIndexes,
        int overlapWordsRemoved,
        String text
) {
}
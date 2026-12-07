package com.example.retrievalpost.model;

public record RankedCandidate(
        Candidate candidate,
        Double rerankScore
) {
}
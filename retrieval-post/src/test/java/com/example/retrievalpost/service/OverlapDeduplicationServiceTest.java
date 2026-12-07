package com.example.retrievalpost.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OverlapDeduplicationServiceTest {

    private final OverlapDeduplicationService service =
            new OverlapDeduplicationService();

    @Test
    void removesOnlyBoundaryOverlap() {

        var merged = service.merge(
                "Tomatoes need water. Water every day.",
                "Water every day. Avoid flooding."
        );

        assertEquals(
                "Tomatoes need water. Water every day. Avoid flooding.",
                merged.text()
        );

        assertEquals(
                3,
                merged.removedWords()
        );
    }

    @Test
    void keepsNonAdjacentRepetition() {

        assertEquals(
                "A B C A D",
                service.merge(
                        "A B C",
                        "A D"
                ).text()
        );
    }

    @Test
    void exactDuplicate() {

        assertEquals(
                "A B",
                service.merge(
                        "A B",
                        "A B"
                ).text()
        );
    }

    @Test
    void normalizesWhitespace() {

        assertEquals(
                "A B C",
                service.merge(
                        "A  B",
                        "B\nC"
                ).text()
        );
    }
}
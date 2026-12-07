package com.example.retrievalpost.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TokenBudgetServiceTest {

    private final TokenBudgetService service =
            new TokenBudgetService(
                    "http://127.0.0.1:1",
                    100
            );

    @Test
    void emptyTextDoesNotRequireRemoteTokenizer() {

        assertEquals(
                0,
                service.count("")
        );
    }

    @Test
    void utf8FallbackCountsBytesRatherThanCharacters() {

        assertEquals(
                5,
                service.conservativeCount("abcă")
        );

        assertEquals(
                0,
                service.conservativeCount("")
        );
    }
}
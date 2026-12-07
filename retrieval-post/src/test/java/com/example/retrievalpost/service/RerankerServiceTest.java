package com.example.retrievalpost.service;

import com.example.retrievalpost.model.*;

import java.util.*;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RerankerServiceTest {

    private final CrossEncoderClient encoder =
            mock(CrossEncoderClient.class);

    private final RerankerService service =
            new RerankerService(encoder, 20, 5);

    private List<Candidate> candidates(int n) {

        return IntStream.range(0, n)
                .mapToObj(i ->
                        new Candidate(
                                "id" + i,
                                "text" + i,
                                Map.of(),
                                0.9
                        ))
                .toList();
    }

    private List<String> ids(RerankResult r) {

        return r.candidates()
                .stream()
                .map(c -> c.candidate().id())
                .toList();
    }

    @Test
    void ranksTwentyDownToFive() {

        var input = candidates(20);

        var scores = IntStream.range(0, 20)
                .mapToObj(i -> (double) i)
                .toList();

        when(encoder.score(eq("q"), anyList()))
                .thenReturn(scores);

        var result = service.rerank("q", input);

        assertEquals(
                List.of(
                        "id19",
                        "id18",
                        "id17",
                        "id16",
                        "id15"
                ),
                ids(result)
        );

        assertTrue(result.rerankingApplied());

        assertFalse(result.fallbackUsed());

        assertEquals(
                input,
                result.baselineCandidates()
        );
    }

    @Test
    void fallbackPreservesOriginalOrder() {

        when(encoder.score(anyString(), anyList()))
                .thenThrow(
                        new IllegalStateException("offline")
                );

        var result =
                service.rerank("q", candidates(20));

        assertEquals(
                List.of(
                        "id0", "id1", "id2",
                        "id3", "id4"
                ),
                ids(result)
        );

        assertTrue(result.fallbackUsed());

        assertFalse(result.rerankingApplied());
    }

    @Test
    void emptyInputDoesNotCallEncoder() {

        assertTrue(
                service.rerank("q", List.of())
                        .candidates()
                        .isEmpty()
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void fewerCandidatesAndStableTies() {

        when(encoder.score(anyString(), anyList()))
                .thenReturn(
                        List.of(1.0, 1.0, 2.0)
                );

        assertEquals(
                List.of("id2", "id0", "id1"),
                ids(
                        service.rerank(
                                "q",
                                candidates(3)
                        )
                )
        );
    }

    @Test
    void malformedScoresTriggerFallback() {

        when(encoder.score(anyString(), anyList()))
                .thenReturn(
                        List.of(Double.NaN)
                );

        assertTrue(
                service.rerank(
                        "q",
                        candidates(2)
                ).fallbackUsed()
        );
    }

    @Test
    void capsInputAtTopN() {

        var input = candidates(25);

        when(encoder.score(anyString(), anyList()))
                .thenReturn(
                        Collections.nCopies(20, 1.0)
                );

        assertEquals(
                20,
                service.rerank("q", input)
                        .baselineCandidates()
                        .size()
        );

        verify(encoder).score(
                eq("q"),
                argThat(x -> x.size() == 20)
        );
    }
}
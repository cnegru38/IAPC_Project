package com.example.retrievalpost.controller;

import com.example.retrievalpost.model.*;
import com.example.retrievalpost.service.*;

import java.util.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PostRetrievalControllerTest {

    @Test
    void normalizedQueryAndFilterArePassedToPipeline() {

        var pre =
                mock(RetrievalPreClient.class);

        var ranker =
                mock(RerankerService.class);

        var stitcher =
                mock(NeighborStitchingService.class);

        var controller =
                new PostRetrievalController(
                        pre,
                        ranker,
                        stitcher
                );

        var candidate = new Candidate(
                "1",
                "tomatoes",
                Map.of(),
                0.3
        );

        var ranked = List.of(
                new RankedCandidate(
                        candidate,
                        2.0
                )
        );

        when(pre.search(
                "Please explain tomatoes???",
                "filter"
        )).thenReturn(
                new PreRetrievalResponse(
                        "Please explain tomatoes???",
                        "explain tomatoes",
                        true,
                        1,
                        List.of(candidate)
                )
        );

        when(ranker.rerank(
                "explain tomatoes",
                List.of(candidate)
        )).thenReturn(
                new RerankResult(
                        List.of(candidate),
                        ranked,
                        true,
                        false,
                        "model",
                        10
                )
        );

        when(stitcher.stitch(
                ranked,
                "filter"
        )).thenReturn(
                new StitchingResult(
                        List.of(),
                        0,
                        2000,
                        "test",
                        0,
                        ""
                )
        );

        var response = controller.search(
                "Please explain tomatoes???",
                "filter"
        );

        assertEquals(
                "explain tomatoes",
                response.get("normalizedQuery")
        );

        assertEquals(
                true,
                response.get("filtered")
        );

        verify(ranker).rerank(
                "explain tomatoes",
                List.of(candidate)
        );

        verify(stitcher).stitch(
                ranked,
                "filter"
        );
    }

    @Test
    void preFailureNeverCallsPostProcessing() {

        var pre =
                mock(RetrievalPreClient.class);

        var ranker =
                mock(RerankerService.class);

        var stitcher =
                mock(NeighborStitchingService.class);

        var controller =
                new PostRetrievalController(
                        pre,
                        ranker,
                        stitcher
                );

        when(pre.search("???", null))
                .thenThrow(
                        new UpstreamException(
                                400,
                                "Invalid query"
                        )
                );

        assertThrows(
                UpstreamException.class,
                () -> controller.search("???", null)
        );

        verifyNoInteractions(
                ranker,
                stitcher
        );
    }
}
package com.example.retrievalpost.service;

import com.example.retrievalpost.model.*;
import com.example.retrievalpost.repository.ChunkRepository;

import java.util.*;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NeighborStitchingServiceTest {

    private final ChunkRepository repository =
            mock(ChunkRepository.class);

    private final TokenBudgetService tokens =
            mock(TokenBudgetService.class);

    private final OverlapDeduplicationService overlap =
            new OverlapDeduplicationService();

    private NeighborStitchingService service(
            int budget) {

        return new NeighborStitchingService(
                repository,
                overlap,
                tokens,
                new MetadataConstraint(),
                1,
                budget
        );
    }

    @BeforeEach
    void counts() {

        when(tokens.count(anyString()))
                .thenAnswer(i ->
                        i.<String>getArgument(0)
                                .length());

        when(tokens.conservativeCount(anyString()))
                .thenAnswer(i ->
                        i.<String>getArgument(0)
                                .getBytes(
                                        StandardCharsets.UTF_8
                                ).length);
    }

    private Candidate c(
            String doc,
            int version,
            int index,
            int page,
            String text) {

        return new Candidate(
                doc + version + index,
                text,
                Map.of(
                        "doc_id", doc,
                        "source", doc + ".pdf",
                        "version", version,
                        "checksum", "hash" + version,
                        "chunk_index", index,
                        "page", page
                ),
                0.5
        );
    }

    private StitchingResult stitch(
            Candidate anchor,
            List<Candidate> neighbors,
            int budget,
            String filter) {

        when(repository.neighbors(
                ChunkIdentity.from(anchor), 1
        )).thenReturn(neighbors);

        return service(budget).stitch(
                List.of(
                        new RankedCandidate(
                                anchor,
                                2.0
                        )
                ),
                filter
        );
    }

    // Required test: first chunk

    @Test
    void firstChunk() {

        var result = stitch(
                c("a", 1, 0, 1, "A B"),

                List.of(
                        c("a", 1, 1, 1, "B C")
                ),

                100,
                null
        );

        assertEquals(
                List.of(0, 1),
                result.contexts()
                        .getFirst()
                        .stitchedChunkIndexes()
        );

        assertEquals(
                "A B C",
                result.text()
        );
    }

    // Required test: last chunk

    @Test
    void lastChunk() {

        var result = stitch(
                c("a", 1, 2, 1, "C D"),

                List.of(
                        c("a", 1, 1, 1, "B C")
                ),

                100,
                null
        );

        assertEquals(
                List.of(1, 2),
                result.contexts()
                        .getFirst()
                        .stitchedChunkIndexes()
        );

        assertEquals(
                "B C D",
                result.text()
        );
    }

    // Required test: single-chunk document

    @Test
    void singleChunk() {

        var result = stitch(
                c("a", 1, 0, 1, "A B"),
                List.of(),
                100,
                null
        );

        assertEquals(
                List.of(0),
                result.contexts()
                        .getFirst()
                        .stitchedChunkIndexes()
        );
    }

    @Test
    void middleChunkDeduplicatesBothNeighbors() {

        var result = stitch(
                c("a", 1, 1, 1, "B C"),

                List.of(
                        c("a", 1, 2, 1, "C D"),
                        c("a", 1, 0, 1, "A B")
                ),

                100,
                null
        );

        assertEquals(
                "A B C D",
                result.text()
        );

        assertEquals(
                2,
                result.contexts()
                        .getFirst()
                        .overlapWordsRemoved()
        );
    }

    @Test
    void rejectsDifferentDocumentAndVersion() {

        var result = stitch(
                c("a", 1, 1, 1, "B C"),

                List.of(
                        c("b", 1, 0, 1, "X"),
                        c("a", 2, 2, 1, "Y")
                ),

                100,
                null
        );

        assertEquals(
                "B C",
                result.text()
        );
    }

    @Test
    void respectsFilter() {

        var result = stitch(
                c("a", 1, 1, 1, "B C"),

                List.of(
                        c("a", 1, 0, 2, "A B"),
                        c("a", 1, 2, 1, "C D")
                ),

                100,

                """
                {
                  "field":"page",
                  "op":"eq",
                  "value":1
                }
                """
        );

        assertEquals(
                "B C D",
                result.text()
        );
    }

    @Test
    void budgetKeepsAnchor() {

        var result = stitch(
                c("a", 1, 1, 1, "B C"),

                List.of(
                        c("a", 1, 0, 1, "A B"),
                        c("a", 1, 2, 1, "C D")
                ),

                3,
                null
        );

        assertEquals(
                "B C",
                result.text()
        );

        assertEquals(
                3,
                result.tokenCount()
        );
    }

    @Test
    void oversizedAnchorIsSkipped() {

        var result = stitch(
                c("a", 1, 0, 1, "A B C"),
                List.of(),
                2,
                null
        );

        assertTrue(
                result.contexts().isEmpty()
        );

        assertEquals(
                1,
                result.skippedAnchors()
        );

        assertEquals(
                0,
                result.tokenCount()
        );
    }

    @Test
    void unavailableTokenizerUsesConservativeBound() {

        when(tokens.count(anyString()))
                .thenThrow(
                        new TokenBudgetService.Unavailable(
                                new RuntimeException()
                        )
                );

        var result = stitch(
                c("a", 1, 0, 1, "A B"),
                List.of(),
                3,
                null
        );

        assertEquals(
                "utf8-byte-upper-bound",
                result.countingMethod()
        );

        assertTrue(
                result.tokenCount() <= 3
        );
    }

    @Test
    void adjacentRankedAnchorsAreMergedWithoutDuplication() {

        var a = c(
                "a", 1, 0, 1, "A B"
        );

        var b = c(
                "a", 1, 1, 1, "B C"
        );

        when(repository.neighbors(
                ChunkIdentity.from(a), 1
        )).thenReturn(List.of(b));

        when(repository.neighbors(
                ChunkIdentity.from(b), 1
        )).thenReturn(List.of(a));

        var result = service(100).stitch(
                List.of(
                        new RankedCandidate(a, 2.0),
                        new RankedCandidate(b, 1.0)
                ),
                null
        );

        assertEquals(
                "A B C",
                result.text()
        );

        assertEquals(
                1,
                result.contexts().size()
        );
    }

    @Test
    void budgetAppliesAcrossDocuments() {

        var a = c(
                "a", 1, 0, 1, "A B"
        );

        var b = c(
                "b", 1, 0, 1, "C D"
        );

        var result = service(5).stitch(
                List.of(
                        new RankedCandidate(a, 2.0),
                        new RankedCandidate(b, 1.0)
                ),
                null
        );

        assertEquals(
                1,
                result.contexts().size()
        );

        assertEquals(
                1,
                result.skippedAnchors()
        );

        assertTrue(
                result.tokenCount() <= 5
        );
    }
}
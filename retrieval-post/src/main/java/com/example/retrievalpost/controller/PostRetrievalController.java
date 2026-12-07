package com.example.retrievalpost.controller;

import com.example.retrievalpost.service.*;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/retrieval-post")
public class PostRetrievalController {

    private static final Logger LOG =
            LoggerFactory.getLogger(
                    PostRetrievalController.class
            );

    private final RetrievalPreClient pre;

    private final RerankerService reranker;

    private final NeighborStitchingService stitching;

    public PostRetrievalController(
            RetrievalPreClient pre,
            RerankerService reranker,
            NeighborStitchingService stitching) {

        this.pre = pre;
        this.reranker = reranker;
        this.stitching = stitching;
    }

    @GetMapping("/rerank")
    public Map<String, Object> rerank(

            @RequestParam String query,

            @RequestParam(required = false)
            String filter) {

        return execute(
                query,
                filter,
                false
        );
    }

    @GetMapping("/search")
    public Map<String, Object> search(

            @RequestParam String query,

            @RequestParam(required = false)
            String filter) {

        return execute(
                query,
                filter,
                true
        );
    }

    private Map<String, Object> execute(
            String query,
            String filter,
            boolean stitch) {

        var input = pre.search(
                query,
                filter
        );

        var ranked = reranker.rerank(
                input.normalizedQuery(),
                input.candidates()
        );

        Map<String, Object> response =
                new LinkedHashMap<>();

        response.put(
                "query",
                input.query()
        );

        response.put(
                "normalizedQuery",
                input.normalizedQuery()
        );

        response.put(
                "filtered",
                input.filtered()
        );

        response.put(
                "retrievedCount",
                ranked.baselineCandidates().size()
        );

        response.put(
                "rerankedCount",
                ranked.candidates().size()
        );

        response.put(
                "rerankingApplied",
                ranked.rerankingApplied()
        );

        response.put(
                "fallbackUsed",
                ranked.fallbackUsed()
        );

        response.put(
                "modelVersion",
                ranked.modelVersion()
        );

        response.put(
                "rerankingLatencyMs",
                ranked.rerankingLatencyMs()
        );

        response.put(
                "baselineCandidates",
                ranked.baselineCandidates()
        );

        response.put(
                "candidates",
                ranked.candidates()
        );

        if (stitch) {

            response.put(
                    "stitching",
                    stitching.stitch(
                            ranked.candidates(),
                            filter
                    )
            );
        }

        return response;
    }

    @ExceptionHandler(UpstreamException.class)
    public ResponseEntity<Map<String, Object>> upstream(
            UpstreamException ex) {

        LOG.warn(
                "Upstream retrieval rejected request: status={}",
                ex.status()
        );

        return ResponseEntity
                .status(ex.status())
                .body(
                        Map.of(
                                "status", ex.status(),
                                "message", ex.getMessage()
                        )
                );
    }
}
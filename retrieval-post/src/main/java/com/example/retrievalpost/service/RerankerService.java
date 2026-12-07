package com.example.retrievalpost.service;

import com.example.retrievalpost.model.Candidate;
import com.example.retrievalpost.model.RankedCandidate;
import com.example.retrievalpost.model.RerankResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RerankerService {

    private static final Logger LOG =
            LoggerFactory.getLogger(
                    RerankerService.class
            );

    private final CrossEncoderClient encoder;

    private final int topN;
    private final int topK;

    public RerankerService(
            CrossEncoderClient encoder,

            @Value("${app.reranker.top-n:20}")
            int topN,

            @Value("${app.reranker.top-k:5}")
            int topK) {

        if (topK < 1
                || topN < topK
                || topN > 100) {

            throw new IllegalArgumentException(
                    "Invalid reranker limits"
            );
        }

        this.encoder = encoder;
        this.topN = topN;
        this.topK = topK;
    }

    public RerankResult rerank(
            String query,
            List<Candidate> input) {

        var baseline = input.stream()
                .limit(topN)
                .toList();

        if (baseline.isEmpty()) {

            return new RerankResult(
                    baseline,
                    List.of(),
                    false,
                    false,
                    CrossEncoderClient.MODEL_VERSION,
                    0
            );
        }

        long start = System.nanoTime();

        List<RankedCandidate> result;

        boolean fallback = false;

        try {

            var scores = encoder.score(
                    query,
                    baseline.stream()
                            .map(Candidate::text)
                            .toList()
            );

            if (scores == null
                    || scores.size() != baseline.size()
                    || scores.stream().anyMatch(
                    s -> s == null
                            || !Double.isFinite(s))) {

                throw new IllegalStateException(
                        "Invalid reranking scores"
                );
            }

            var ranked =
                    new ArrayList<RankedCandidate>();

            for (int i = 0;
                 i < baseline.size();
                 i++) {

                ranked.add(
                        new RankedCandidate(
                                baseline.get(i),
                                scores.get(i)
                        )
                );
            }

            ranked.sort(
                    Comparator.comparing(
                            RankedCandidate::rerankScore
                    ).reversed()
            );

            result = ranked.stream()
                    .limit(topK)
                    .toList();

        } catch (RuntimeException ex) {

            fallback = true;

            LOG.warn(
                    "Cross-encoder failed; "
                            + "preserving baseline order ({})",
                    ex.getClass().getSimpleName()
            );

            result = baseline.stream()
                    .limit(topK)
                    .map(c ->
                            new RankedCandidate(c, null))
                    .toList();
        }

        long latency =
                (System.nanoTime() - start)
                        / 1_000_000;

        LOG.info(
                "Rerank model={} input={} output={} "
                        + "fallback={} latencyMs={}",
                CrossEncoderClient.MODEL_VERSION,
                baseline.size(),
                result.size(),
                fallback,
                latency
        );

        return new RerankResult(
                baseline,
                result,
                !fallback,
                fallback,
                CrossEncoderClient.MODEL_VERSION,
                latency
        );
    }
}
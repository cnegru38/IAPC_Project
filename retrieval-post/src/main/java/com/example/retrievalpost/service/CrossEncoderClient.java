package com.example.retrievalpost.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class CrossEncoderClient {

    public static final String MODEL_VERSION =
            "cross-encoder/ms-marco-MiniLM-L6-v2"
                    + "@f130f2b05c9b70e021b4833afe43c6993e2c7563";

    private final RestClient client;
    private final String url;

    public CrossEncoderClient(
            @Value("${app.reranker.url}")
            String url,

            @Value("${app.reranker.timeout-ms:5000}")
            int timeout) {

        this.url = url;
        this.client = HttpClients.create(timeout);
    }

    public record ScoreRequest(
            String query,
            List<String> passages
    ) {
    }

    public record ScoreResponse(
            List<Double> scores,
            String modelVersion
    ) {
    }

    public List<Double> score(
            String query,
            List<String> passages) {

        var response = client.post()
                .uri(url + "/score")
                .body(new ScoreRequest(query, passages))
                .retrieve()
                .body(ScoreResponse.class);

        if (response == null
                || !MODEL_VERSION.equals(
                response.modelVersion())
                || response.scores() == null
                || response.scores().size()
                != passages.size()
                || response.scores().stream()
                .anyMatch(x ->
                        x == null
                                || !Double.isFinite(x))) {

            throw new IllegalStateException(
                    "Invalid or unexpected "
                            + "cross-encoder response"
            );
        }

        return response.scores();
    }
}
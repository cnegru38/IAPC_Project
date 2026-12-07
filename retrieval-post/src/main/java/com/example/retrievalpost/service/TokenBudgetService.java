package com.example.retrievalpost.service;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class TokenBudgetService {

    public static final String TOKENIZER =
            "Xenova/llama3-tokenizer"
                    + "@72bff9ee09897a16b3b4b2b9995fecb0bfa7dbe6";

    private final RestClient client;

    private final String url;

    public TokenBudgetService(

            @Value("${app.reranker.url}")
            String url,

            @Value("${app.stitching.tokenizer-timeout-ms:1500}")
            int timeout) {

        this.url = url;

        this.client =
                HttpClients.create(timeout);
    }

    public record TokenRequest(
            String text
    ) {
    }

    public record TokenResponse(
            int tokenCount,
            String tokenizer
    ) {
    }

    public static class Unavailable
            extends RuntimeException {

        public Unavailable(Throwable cause) {
            super(cause);
        }
    }

    public int count(String text) {

        if (text.isEmpty()) {
            return 0;
        }

        try {

            var response = client.post()
                    .uri(url + "/tokens")
                    .body(new TokenRequest(text))
                    .retrieve()
                    .body(TokenResponse.class);

            if (response == null
                    || response.tokenCount() < 0
                    || !TOKENIZER.equals(
                    response.tokenizer())) {

                throw new IllegalStateException(
                        "Unexpected tokenizer response"
                );
            }

            return response.tokenCount();

        } catch (RuntimeException ex) {

            throw new Unavailable(ex);
        }
    }

    public int conservativeCount(String text) {

        return text.getBytes(
                StandardCharsets.UTF_8
        ).length;
    }
}
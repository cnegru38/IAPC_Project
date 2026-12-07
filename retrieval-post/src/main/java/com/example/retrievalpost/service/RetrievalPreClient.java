package com.example.retrievalpost.service;

import com.example.retrievalpost.model.PreRetrievalResponse;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class RetrievalPreClient {

    private final RestClient client;
    private final String baseUrl;

    public RetrievalPreClient(
            @Value("${app.retrieval-pre-url}")
            String baseUrl,

            @Value("${app.retrieval-pre-timeout-ms:30000}")
            int timeout) {

        this.baseUrl = baseUrl;
        this.client = HttpClients.create(timeout);
    }

    public PreRetrievalResponse search(
            String query,
            String filter) {

        var builder = UriComponentsBuilder
                .fromUriString(baseUrl)
                .path("/api/retrieval-pre/search")
                .queryParam("query", "{query}");

        Map<String, String> values =
                new HashMap<>();

        values.put("query", query);

        if (filter != null && !filter.isBlank()) {

            builder.queryParam("filter", "{filter}");
            values.put("filter", filter);
        }

        try {

            var response = client.get()
                    .uri(builder.encode()
                            .buildAndExpand(values)
                            .toUri())
                    .retrieve()
                    .body(PreRetrievalResponse.class);

            if (response == null
                    || response.candidates() == null
                    || response.normalizedQuery() == null
                    || response.normalizedQuery().isBlank()) {

                throw new UpstreamException(
                        502,
                        "Invalid retrieval-pre response; "
                                + "verify Story 3 integration"
                );
            }

            return response;

        } catch (RestClientResponseException ex) {

            if (ex.getStatusCode().value() == 400) {

                throw new UpstreamException(
                        400,
                        "retrieval-pre rejected the query "
                                + "or filter: "
                                + ex.getResponseBodyAsString()
                );
            }

            throw new UpstreamException(
                    502,
                    "retrieval-pre returned HTTP "
                            + ex.getStatusCode().value()
            );

        } catch (RestClientException ex) {

            throw new UpstreamException(
                    502,
                    "retrieval-pre is unavailable"
            );
        }
    }
}
package com.example.retrievalpost.service;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

final class HttpClients {

    private HttpClients() {
    }

    static RestClient create(int timeoutMs) {

        var http = HttpClient.newBuilder()
                .connectTimeout(
                        Duration.ofMillis(timeoutMs)
                )
                .build();

        var factory =
                new JdkClientHttpRequestFactory(http);

        factory.setReadTimeout(
                Duration.ofMillis(timeoutMs)
        );

        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}
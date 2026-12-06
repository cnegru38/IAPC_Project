package com.example.ingestdynamic.rag.config.data;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ingest.dynamic.fetch")
public record FetchProperties(int maxBytes, int timeoutSeconds, int maxRedirects) {}

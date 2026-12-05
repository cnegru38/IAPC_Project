package com.example.ingestdynamic.rag.config.data;

public record FetchedContent(String url, String contentType, byte[] bytes) {}

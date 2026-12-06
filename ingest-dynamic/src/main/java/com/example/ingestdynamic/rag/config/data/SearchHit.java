package com.example.ingestdynamic.rag.config.data;

public record SearchHit(String source, Object version, Object chunkIndex, String text) {}

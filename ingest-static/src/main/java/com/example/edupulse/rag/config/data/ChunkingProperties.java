package com.example.edupulse.rag.config.data;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ingest.static.chunking")
public record ChunkingProperties(
        int chunkSize,           // characters
        int overlapSentences) {  // whole sentences repeated at the start of the next chunk

    public ChunkingProperties {
        if (chunkSize < 1) throw new IllegalArgumentException("chunk-size cannot be 0 or lower");
        if (overlapSentences < 0) throw new IllegalArgumentException("overlap-sentences must be at least 0");
    }
}

// potential TODO here: throw a warning if chunk size is really low (under 10)
// but this is probably not needed
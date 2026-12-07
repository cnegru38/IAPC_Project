package com.example.retrievalpost.model;

import java.util.Map;

public record ChunkIdentity(
        String docId,
        String source,
        String version,
        String checksum,
        int index
) {

    public static ChunkIdentity from(Candidate c) {

        Map<String, Object> metadata = c.metadata();

        return new ChunkIdentity(
                required(metadata, "doc_id"),
                required(metadata, "source"),
                required(metadata, "version"),
                required(metadata, "checksum"),
                Integer.parseInt(
                        required(metadata, "chunk_index")
                )
        );
    }

    private static String required(
            Map<String, Object> metadata,
            String field) {

        Object value = metadata == null
                ? null
                : metadata.get(field);

        if (value == null
                || value.toString().isBlank()) {

            throw new IllegalArgumentException(
                    "Missing chunk metadata: " + field
            );
        }

        return value.toString();
    }

    public boolean sameDocument(
            ChunkIdentity other) {

        return docId.equals(other.docId)
                && source.equals(other.source)
                && version.equals(other.version)
                && checksum.equals(other.checksum);
    }
}
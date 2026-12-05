package com.example.ingestdynamic.rag.config.service;

import com.example.ingestdynamic.rag.config.data.Chunk;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ChunkDocumentFactory {

    /** readable slug of the URL plus 8 hash characters */
    public String docId(String url) {
        String slug = url.replaceFirst("^https?://", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.length() > 60) {
            slug = slug.substring(0, 60).replaceAll("-$", "");
        }
        return slug + "-" + checksum(url.getBytes(StandardCharsets.UTF_8)).substring(0, 8);
    }

    /** SHA-256 of the file bytes, as lowercase hex. */
    public String checksum(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Same doc + version + chunk position always gives the same UUID, so re-inserting overwrites. */
    public String chunkId(String docId, int version, int chunkIndex) {
        String key = docId + ":" + version + ":" + chunkIndex;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public List<Document> toDocuments(String docId, String url, int version, String checksum,
                                      Instant fetchedAt, List<Chunk> chunks) {
        return chunks.stream()
                .map(c -> Document.builder()
                        .id(chunkId(docId, version, c.index()))
                        .text(c.text())
                        .metadata(Map.of(
                                "doc_id", docId,
                                "version", version,
                                "source", url,
                                "fetched_at", fetchedAt.toString(),
                                "valid_from", fetchedAt.toString(),
                                "is_latest", true,
                                "page", c.startPage(),
                                "chunk_index", c.index(),
                                "checksum", checksum))
                        .build())
                .toList();
    }
}

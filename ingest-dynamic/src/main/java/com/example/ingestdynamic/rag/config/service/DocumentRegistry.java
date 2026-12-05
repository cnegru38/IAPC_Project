package com.example.ingestdynamic.rag.config.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class DocumentRegistry {

    private final JdbcTemplate jdbc;

    public DocumentRegistry(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> findChecksum(String docId) {
        return jdbc.queryForList("SELECT checksum FROM documents WHERE doc_id = ?",
                        String.class, docId)
                .stream().findFirst();
    }

    public List<Map<String, Object>> findChunks(String docId) {
        return jdbc.queryForList("""
        SELECT (metadata->>'chunk_index')::int AS chunk_index,
               (metadata->>'page')::int        AS page,
               content
        FROM vector_store
        WHERE metadata->>'doc_id' = ?
          AND metadata->>'is_latest' = 'true'
        ORDER BY chunk_index
        """, docId);
    }

    public List<Map<String, Object>> findChunksOfVersion(String docId, int version) {
        return jdbc.queryForList("""
        SELECT (metadata->>'chunk_index')::int AS chunk_index,
               (metadata->>'page')::int        AS page,
               content
        FROM vector_store
        WHERE metadata->>'doc_id' = ?
          AND metadata->>'version' = ?
        ORDER BY chunk_index
        """, docId, String.valueOf(version));
    }

    public void deleteChunks(String docId) {
        jdbc.update("DELETE FROM vector_store WHERE metadata->>'doc_id' = ?", docId);
    }

    public void save(String docId, int version, String checksum, String source) {
        jdbc.update("""
            INSERT INTO documents (doc_id, version, checksum, source)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (doc_id) DO UPDATE
            SET version = EXCLUDED.version, checksum = EXCLUDED.checksum,
                source = EXCLUDED.source, ingested_at = now()
            """, docId, version, checksum, source);
    }

    /** Held until the current transaction ends. Requests for the same doc_id run one at a time. */
    public void lock(String docId) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> { }, docId);
    }

    public Optional<String> findSource(String docId) {
        return jdbc.queryForList("SELECT source FROM documents WHERE doc_id = ?", String.class, docId)
                .stream().findFirst();
    }

    public Optional<Integer> findVersion(String docId) {
        return jdbc.query("SELECT version FROM documents WHERE doc_id = ?", (rs, i) -> rs.getInt(1), docId)
                .stream().findFirst();
    }

    public void markNotLatest(String docId) {
        jdbc.update("""
            UPDATE vector_store
               SET metadata = jsonb_set(metadata::jsonb, '{is_latest}', 'false'::jsonb)
             WHERE metadata->>'doc_id' = ? AND metadata->>'is_latest' = 'true'
            """, docId);
    }
}

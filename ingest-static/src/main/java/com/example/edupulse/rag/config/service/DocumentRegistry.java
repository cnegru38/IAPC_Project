package com.example.edupulse.rag.config.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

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

    public void save(String docId, int version, String checksum, String source) {
        jdbc.update("INSERT INTO documents (doc_id, version, checksum, source) VALUES (?, ?, ?, ?)",
                docId, version, checksum, source);
    }
}

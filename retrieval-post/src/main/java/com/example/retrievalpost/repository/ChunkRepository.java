package com.example.retrievalpost.repository;

import com.example.retrievalpost.model.Candidate;
import com.example.retrievalpost.model.ChunkIdentity;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChunkRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private final ObjectMapper mapper =
            new ObjectMapper();

    public ChunkRepository(
            NamedParameterJdbcTemplate jdbc) {

        this.jdbc = jdbc;
    }

    public List<Candidate> neighbors(
            ChunkIdentity anchor,
            int window) {

        List<String> indexes = new ArrayList<>();

        for (int offset = -window;
             offset <= window;
             offset++) {

            if (offset != 0
                    && (long) anchor.index() + offset >= 0
                    && (long) anchor.index() + offset
                    <= Integer.MAX_VALUE) {

                indexes.add(
                        Integer.toString(
                                anchor.index() + offset
                        )
                );
            }
        }

        if (indexes.isEmpty()) {
            return List.of();
        }

        String sql = """
                SELECT id,
                       content,
                       metadata::text AS metadata_json
                FROM vector_store
                WHERE metadata->>'doc_id' = :docId
                  AND metadata->>'source' = :source
                  AND metadata->>'version' = :version
                  AND metadata->>'checksum' = :checksum
                  AND metadata->>'chunk_index' IN (:indexes)
                """;

        var params = Map.of(
                "docId", anchor.docId(),
                "source", anchor.source(),
                "version", anchor.version(),
                "checksum", anchor.checksum(),
                "indexes", indexes
        );

        return jdbc.query(sql, params, (rs, row) -> {

            try {

                Map<String, Object> metadata =
                        mapper.readValue(
                                rs.getString(
                                        "metadata_json"
                                ),
                                new TypeReference<
                                        Map<String, Object>
                                        >() {}
                        );

                return new Candidate(
                        rs.getString("id"),
                        rs.getString("content"),
                        metadata,
                        null
                );

            } catch (Exception ex) {

                throw new java.sql.SQLException(
                        "Invalid stored chunk metadata",
                        ex
                );
            }
        });
    }
}
package com.example.edupulse;

import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.service.IngestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// NOTE: these tests require a valid connection to the edupulse database to run
// make sure the docker engine is running before running these

@SpringBootTest
class IngestionServiceTest {

    @Autowired IngestionService service;
    @Autowired JdbcTemplate jdbc;

    private static final Path PDF = Path.of("src/main/resources/edupulse/files/pdf1.pdf");

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM vector_store WHERE metadata->>'doc_id' = 'pdf1'");
        jdbc.update("DELETE FROM documents WHERE doc_id = 'pdf1'");
    }

    private int storedChunks() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM vector_store WHERE metadata->>'doc_id' = 'pdf1'",
                Integer.class);
    }

    @Test
    void firstIngestStoresChunks() {
        IngestResult r = service.ingest(PDF);
        assertEquals(IngestStatus.INGESTED, r.status());
        assertTrue(r.chunks() > 0);
        assertEquals(r.chunks(), storedChunks());
    }

    @Test
    void secondIngestIsSkipped() {
        service.ingest(PDF);
        int before = storedChunks();

        IngestResult r = service.ingest(PDF);

        assertEquals(IngestStatus.SKIPPED_UNCHANGED, r.status());
        assertEquals(before, storedChunks());
    }

    @Test
    void lostRegistryRowStillCreatesNoDuplicates() {
        service.ingest(PDF);
        int before = storedChunks();
        jdbc.update("DELETE FROM documents WHERE doc_id = 'pdf1'");

        service.ingest(PDF);

        assertEquals(before, storedChunks());
    }

    @Test
    void changedFileIsRejectedAndStoresNothing() {
        jdbc.update("INSERT INTO documents (doc_id, version, checksum, source) "
                + "VALUES ('pdf1', 1, 'old-checksum', 'pdf1.pdf')");

        IngestResult r = service.ingest(PDF);

        assertEquals(IngestStatus.REJECTED_CHANGED, r.status());
        assertEquals(0, storedChunks());
    }
}

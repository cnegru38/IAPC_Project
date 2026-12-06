package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.controllers.IngestionController;
import com.example.ingestdynamic.rag.config.data.IngestResult;
import com.example.ingestdynamic.rag.config.data.IngestStatus;
import com.example.ingestdynamic.rag.config.exception.FetchException;
import com.example.ingestdynamic.rag.config.service.IngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class IngestionControllerTest {

    private final IngestionService service = mock(IngestionService.class);
    private final IngestionController controller = new IngestionController(service, "secret");

    @Test
    void correctKeyStartsTheIngest() {
        when(service.ingest("https://example.com/a")).thenReturn(new IngestResult(IngestStatus.INGESTED, 3));

        IngestResult result = controller.ingest("secret", new IngestionController.IngestRequest(" https://example.com/a "));

        assertEquals(3, result.chunks());
    }

    @Test
    void wrongOrMissingKeyIsRejectedAndNothingIsIngested() {
        var request = new IngestionController.IngestRequest("https://example.com/a");

        assertThrows(ResponseStatusException.class, () -> controller.ingest("nope", request));
        assertThrows(ResponseStatusException.class, () -> controller.ingest(null, request));
        verifyNoInteractions(service);
    }

    @Test
    void blankUrlIsRejected() {
        assertThrows(ResponseStatusException.class,
                () -> controller.ingest("secret", new IngestionController.IngestRequest("  ")));
    }

    @Test
    void blankKeyIsRefusedAtStartup() {
        assertThrows(IllegalStateException.class, () -> new IngestionController(service, " "));
    }

    @Test
    void oneFailedUrlDoesNotStopTheRestOfTheBatch() {
        when(service.ingest("https://example.com/a")).thenReturn(new IngestResult(IngestStatus.INGESTED, 3));
        when(service.ingest("https://example.com/bad")).thenThrow(new FetchException(HttpStatus.BAD_GATEWAY, "Remote server answered 404"));
        when(service.ingest("https://example.com/c")).thenReturn(new IngestResult(IngestStatus.INGESTED, 5));

        Map<String, IngestResult> results = controller.ingestBatch("secret", new IngestionController.BatchRequest(
                List.of("https://example.com/a", "https://example.com/bad", "https://example.com/c")));

        assertEquals(IngestStatus.INGESTED, results.get("https://example.com/a").status());
        assertEquals(IngestStatus.FAILED, results.get("https://example.com/bad").status());
        assertEquals(IngestStatus.INGESTED, results.get("https://example.com/c").status());
        verify(service, times(3)).ingest(anyString());
    }

    @Test
    void batchNeedsTheKeyAndHasASizeLimit() {
        var tooMany = new IngestionController.BatchRequest(java.util.Collections.nCopies(21, "https://example.com/a"));

        assertThrows(ResponseStatusException.class, () -> controller.ingestBatch("nope", tooMany));
        assertThrows(ResponseStatusException.class, () -> controller.ingestBatch("secret", tooMany));
        verifyNoInteractions(service);
    }
}
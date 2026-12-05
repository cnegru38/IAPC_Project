package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.data.FetchProperties;
import com.example.ingestdynamic.rag.config.data.FetchedContent;
import com.example.ingestdynamic.rag.config.exception.FetchException;
import com.example.ingestdynamic.rag.config.service.UrlFetcher;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.*;
import static java.nio.charset.StandardCharsets.UTF_8;

class UrlFetcherTest {

    private HttpServer server;
    private String base;
    private final UrlFetcher open = new UrlFetcher(new FetchProperties(1000, 5, 3), false);

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", ex -> reply(ex, 200, "text/plain", "hello".getBytes(UTF_8)));
        server.createContext("/big", ex -> reply(ex, 200, "text/plain", new byte[2000]));
        server.createContext("/missing", ex -> reply(ex, 404, "text/plain", new byte[0]));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private static void reply(HttpExchange ex, int status, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().add("Content-Type", type);
        ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            ex.getResponseBody().write(body);
        }
        ex.close();
    }

    @Test
    void fetchesContentAndContentType() {
        FetchedContent content = open.fetch(base + "/ok");
        assertEquals("hello", new String(content.bytes(), UTF_8));
        assertTrue(content.contentType().startsWith("text/plain"));
    }

    @Test
    void tooLargeContentIsRejected() {
        FetchException e = assertThrows(FetchException.class, () -> open.fetch(base + "/big"));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, e.getStatusCode());
    }

    @Test
    void remoteErrorBecomesBadGateway() {
        FetchException e = assertThrows(FetchException.class, () -> open.fetch(base + "/missing"));
        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatusCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "file:///etc/passwd",
            "ftp://example.com/file",
            "http://user:pw@example.com/",
            "http://localhost:8080/x",
            "http://127.0.0.1/x",
            "http://10.0.0.5/x",
            "http://192.168.1.10/x",
            "http://169.254.169.254/latest/meta-data",
            "http://[::1]/x"})
    void unsafeUrlsAreRejected(String url) {
        UrlFetcher strict = new UrlFetcher(new FetchProperties(1000, 5, 3));
        FetchException e = assertThrows(FetchException.class, () -> strict.fetch(url));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }
}

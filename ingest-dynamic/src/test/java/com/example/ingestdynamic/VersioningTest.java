package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.data.ChunkingProperties;
import com.example.ingestdynamic.rag.config.data.FetchedContent;
import com.example.ingestdynamic.rag.config.data.SearchHit;
import com.example.ingestdynamic.rag.config.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.*;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class VersioningTest {

    private static final String URL = "https://example.com/tomatoes";

    private final UrlFetcher fetcher = mock(UrlFetcher.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final DocumentRegistry registry = mock(DocumentRegistry.class);

    // stand-ins for the vector_store and documents tables
    private final List<Document> stored = new ArrayList<>();
    private final Map<String, String> checksums = new HashMap<>();
    private final Map<String, Integer> versions = new HashMap<>();

    private IngestionService service;

    @BeforeEach
    void wireInMemoryTables() {
        service = new IngestionService(fetcher, new HtmlTextExtractor(), new MarkdownTextExtractor(),
                new PdfExtractor(), new TextCleaner(), new Chunker(new ChunkingProperties(400, 1)),
                new ChunkDocumentFactory(), vectorStore, registry);

        doAnswer(inv -> { stored.addAll(inv.getArgument(0)); return null; })
                .when(vectorStore).add(anyList());

        doAnswer(inv -> {
            String docId = inv.getArgument(0);
            stored.replaceAll(d -> docId.equals(d.getMetadata().get("doc_id")) ? withLatest(d, false) : d);
            return null;
        }).when(registry).markNotLatest(anyString());

        when(registry.findChecksum(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(checksums.get((String) inv.getArgument(0))));
        when(registry.findVersion(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(versions.get((String) inv.getArgument(0))));
        doAnswer(inv -> {
            versions.put(inv.getArgument(0), inv.getArgument(1));
            checksums.put(inv.getArgument(0), inv.getArgument(2));
            return null;
        }).when(registry).save(anyString(), anyInt(), anyString(), anyString());

        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenAnswer(inv -> filteredBy(inv.getArgument(0)));
    }

    @Test
    void defaultQueryReturnsTheLatestVersionAndAnExplicitVersionReturnsTheOlderContent() {
        ingest("<html><body><article><p>Tomatoes need six hours of sun.</p></article></body></html>");
        ingest("<html><body><article><p>Tomatoes need eight hours of sun.</p></article></body></html>");

        // both versions are kept in the store
        assertEquals(Set.of(1, 2), stored.stream().map(d -> d.getMetadata().get("version")).collect(Collectors.toSet()));

        // default query: the latest version only
        List<SearchHit> latest = service.search("sun", 10, null);
        assertFalse(latest.isEmpty());
        assertTrue(latest.stream().allMatch(h -> Integer.valueOf(2).equals(h.version())));
        assertTrue(latest.stream().allMatch(h -> h.text().contains("eight hours")));

        // explicit version: the older content
        List<SearchHit> older = service.search("sun", 10, 1);
        assertFalse(older.isEmpty());
        assertTrue(older.stream().allMatch(h -> Integer.valueOf(1).equals(h.version())));
        assertTrue(older.stream().allMatch(h -> h.text().contains("six hours")));
    }

    private void ingest(String html) {
        when(fetcher.fetch(URL)).thenReturn(new FetchedContent(URL, "text/html", html.getBytes(UTF_8)));
        service.ingest(URL);
    }

    private Document withLatest(Document d, boolean latest) {
        Map<String, Object> metadata = new HashMap<>(d.getMetadata());
        metadata.put("is_latest", latest);
        return Document.builder().id(d.getId()).text(d.getText()).metadata(metadata).build();
    }

    // the real store applies the filter in SQL; here we apply the same simple "key == value" in memory
    private List<Document> filteredBy(SearchRequest request) {
        Filter.Expression filter = request.getFilterExpression();
        String key = ((Filter.Key) filter.left()).key();
        String wanted = String.valueOf(((Filter.Value) filter.right()).value());
        return stored.stream()
                .filter(d -> wanted.equals(String.valueOf(d.getMetadata().get(key))))
                .toList();
    }
}

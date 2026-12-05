package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.data.ChunkingProperties;
import com.example.ingestdynamic.rag.config.data.FetchedContent;
import com.example.ingestdynamic.rag.config.data.IngestResult;
import com.example.ingestdynamic.rag.config.data.IngestStatus;
import com.example.ingestdynamic.rag.config.exception.FetchException;
import com.example.ingestdynamic.rag.config.service.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IngestionServiceTest {

    private final UrlFetcher fetcher = mock(UrlFetcher.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final DocumentRegistry registry = mock(DocumentRegistry.class);
    private final ChunkDocumentFactory factory = new ChunkDocumentFactory();
    private final IngestionService service = new IngestionService(fetcher, new HtmlTextExtractor(),
            new MarkdownTextExtractor(), new PdfExtractor(), new TextCleaner(),
            new Chunker(new ChunkingProperties(400, 1)), new ChunkDocumentFactory(), vectorStore, registry);

    private byte[] sample(String name) throws Exception {
        return getClass().getResourceAsStream("/samples/" + name).readAllBytes();
    }

    @SuppressWarnings("unchecked")
    private List<Document> storedDocuments() {
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        return captor.getValue();
    }

    @Test
    void webPageIsStoredWithItsUrlAsSource() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html; charset=utf-8", sample("wikipedia.html")));

        IngestResult result = service.ingest(url);

        assertEquals(IngestStatus.INGESTED, result.status());
        List<Document> docs = storedDocuments();
        assertEquals(result.chunks(), docs.size());
        assertTrue(docs.stream().allMatch(d -> url.equals(d.getMetadata().get("source"))));
        verify(registry).save(anyString(), eq(1), anyString(), eq(url));
    }

    @Test
    void remotePdfIsStoredWithAllItsChunks() throws Exception {
        String url = "https://www.extension.purdue.edu/extmedia/ho/ho-32-w.pdf";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "application/pdf", sample("ho-32-w.pdf")));

        assertEquals(134, service.ingest(url).chunks());
    }

    @Test
    void markdownFromRawGithubIsRecognisedByItsFileEnding() throws Exception {
        String url = "https://raw.githubusercontent.com/danielbrendel/hortusfox-web/main/README.md";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/plain; charset=utf-8", sample("hortusfox-README.md")));

        assertTrue(service.ingest(url).chunks() > 0);
    }

    @Test
    void unsupportedContentTypeStoresNothing() {
        String url = "https://example.com/evil.png";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "image/png", new byte[]{1, 2, 3}));

        assertThrows(FetchException.class, () -> service.ingest(url));
        verifyNoInteractions(vectorStore);
        verify(registry, never()).markNotLatest(anyString());
        verify(registry, never()).save(anyString(), anyInt(), anyString(), anyString());
    }

    @Test
    void everyChunkCarriesTheSourceUrlAndTheFetchDate() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html", sample("wikipedia.html")));

        Instant before = Instant.now();
        service.ingest(url);
        Instant after = Instant.now();

        for (Document d : storedDocuments()) {
            assertEquals(url, d.getMetadata().get("source"));
            Instant fetched = Instant.parse((String) d.getMetadata().get("fetched_at"));
            assertFalse(fetched.isBefore(before));
            assertFalse(fetched.isAfter(after));
        }
    }

    @Test
    void newVersionKeepsOldChunksAndMarksThemNotLatest() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        String docId = factory.docId(url);
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html", sample("wikipedia.html")));
        when(registry.findChecksum(docId)).thenReturn(Optional.of("old-checksum"));
        when(registry.findVersion(docId)).thenReturn(Optional.of(1));

        IngestResult result = service.ingest(url);

        assertEquals(IngestStatus.UPDATED, result.status());
        InOrder order = inOrder(registry, vectorStore);
        order.verify(registry).markNotLatest(docId);
        order.verify(vectorStore).add(anyList());
        order.verify(registry).save(eq(docId), eq(2), anyString(), eq(url));
        verify(registry, never()).deleteChunks(anyString());

        for (Document d : storedDocuments()) {
            assertEquals(2, d.getMetadata().get("version"));
            assertEquals(true, d.getMetadata().get("is_latest"));
            assertEquals(d.getMetadata().get("fetched_at"), d.getMetadata().get("valid_from"));
        }
    }

    @Test
    void unchangedPageCreatesNoNewVersion() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        byte[] html = sample("wikipedia.html");
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html", html));
        when(registry.findChecksum(factory.docId(url))).thenReturn(Optional.of(factory.checksum(html)));

        assertEquals(IngestStatus.SKIPPED_UNCHANGED, service.ingest(url).status());
        verifyNoInteractions(vectorStore);
        verify(registry, never()).markNotLatest(anyString());
    }

    @Test
    void firstIngestIsVersionOneAndLatest() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html", sample("wikipedia.html")));

        service.ingest(url);

        verify(registry).save(anyString(), eq(1), anyString(), eq(url));
        assertTrue(storedDocuments().stream().allMatch(d -> Boolean.TRUE.equals(d.getMetadata().get("is_latest"))));
    }

    @Test
    void defaultSearchFiltersOnTheLatestVersion() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        service.search("tomato", 5, null);

        assertTrue(searchFilter().contains("is_latest"));
    }

    @Test
    void searchWithExplicitVersionFiltersOnThatVersion() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        service.search("tomato", 5, 1);

        String filter = searchFilter();
        assertTrue(filter.contains("version"));
        assertFalse(filter.contains("is_latest"));
    }

    @Test
    void documentIsLockedBeforeTheUrlIsFetched() throws Exception {
        String url = "https://en.wikipedia.org/wiki/Tomato";
        when(fetcher.fetch(url)).thenReturn(new FetchedContent(url, "text/html", sample("wikipedia.html")));

        service.ingest(url);

        InOrder order = inOrder(registry, fetcher);
        order.verify(registry).lock(factory.docId(url));
        order.verify(fetcher).fetch(url);
    }

    private String searchFilter() {
        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        return captor.getValue().getFilterExpression().toString();
    }
}

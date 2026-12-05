package com.example.ingestdynamic.rag.config.service;

import com.example.ingestdynamic.rag.config.data.*;
import com.example.ingestdynamic.rag.config.exception.DocumentConflictException;
import com.example.ingestdynamic.rag.config.exception.FetchException;
import com.example.ingestdynamic.rag.config.exception.PdfReadException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class IngestionService {

    private final UrlFetcher fetcher;
    private final HtmlTextExtractor htmlExtractor;
    private final MarkdownTextExtractor markdownExtractor;
    private final PdfExtractor pdfExtractor;
    private final TextCleaner cleaner;
    private final Chunker chunker;
    private final ChunkDocumentFactory factory;
    private final VectorStore vectorStore;
    private final DocumentRegistry registry;

    public IngestionService(UrlFetcher fetcher, HtmlTextExtractor htmlExtractor, MarkdownTextExtractor markdownExtractor,
                            PdfExtractor pdfExtractor, TextCleaner cleaner, Chunker chunker,
                            ChunkDocumentFactory factory, VectorStore vectorStore,
                            DocumentRegistry registry) {
        this.fetcher = fetcher;
        this.htmlExtractor = htmlExtractor;
        this.markdownExtractor = markdownExtractor;
        this.pdfExtractor = pdfExtractor;
        this.cleaner = cleaner;
        this.chunker = chunker;
        this.factory = factory;
        this.vectorStore = vectorStore;
        this.registry = registry;
    }

    @Transactional(rollbackFor = Exception.class)
    public IngestResult ingest(String url) {
        String docId = factory.docId(url);
        registry.lock(docId);

        FetchedContent content = fetcher.fetch(url);
        Instant fetchedAt = Instant.now();

        registry.findSource(docId).ifPresent(source -> {
            if (!source.equals(url)) {
                throw new DocumentConflictException("doc_id '" + docId + "' already belongs to " + source);
            }
        });

        String checksum = factory.checksum(content.bytes());
        Optional<String> known = registry.findChecksum(docId);
        if (known.isPresent() && known.get().equals(checksum)) {
            return new IngestResult(IngestStatus.SKIPPED_UNCHANGED, 0);
        }

        List<PdfPage> pages = toPages(content).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
        List<Chunk> chunks = chunker.chunk(pages);
        if (chunks.isEmpty()) {
            throw new FetchException(HttpStatus.UNPROCESSABLE_ENTITY, "No text could be extracted from " + url);
        }

        int version = registry.findVersion(docId).orElse(0) + 1;
        List<Document> documents = factory.toDocuments(docId, url, version, checksum, fetchedAt, chunks);

        registry.markNotLatest(docId);
        vectorStore.add(documents);
        registry.save(docId, version, checksum, url);
        return new IngestResult(known.isPresent() ? IngestStatus.UPDATED : IngestStatus.INGESTED, documents.size());
    }

    private List<PdfPage> toPages(FetchedContent content) {
        String type = content.contentType() == null ? "" : content.contentType().toLowerCase();
        String path = URI.create(content.url()).getPath().toLowerCase();

        if (type.contains("pdf") || path.endsWith(".pdf")) {
            return pdfExtractor.extract(content.bytes());
        }
        if (type.contains("html")) {
            return List.of(new PdfPage(1, htmlExtractor.extract(content.bytes(), content.url())));
        }
        if (path.endsWith(".md")) {
            return List.of(new PdfPage(1, markdownExtractor.extract(content.bytes())));
        }
        throw new FetchException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported content type: " + type);
    }

    public List<SearchHit> search(String query, int topK, Integer version) {
        String filter = version == null ? "is_latest == true" : "version == " + version;
        SearchRequest request = SearchRequest.builder().query(query).topK(topK).filterExpression(filter).build();
        return vectorStore.similaritySearch(request).stream()
                .map(d -> new SearchHit(
                        String.valueOf(d.getMetadata().get("source")),
                        d.getMetadata().get("version"),
                        d.getMetadata().get("chunk_index"),
                        d.getText()))
                .toList();
    }

    public List<Map<String, Object>> chunksOf(String url, Integer version) {
        String docId = factory.docId(url);
        return version == null ? registry.findChunks(docId) : registry.findChunksOfVersion(docId, version);
    }
}
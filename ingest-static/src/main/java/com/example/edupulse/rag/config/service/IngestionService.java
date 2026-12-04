package com.example.edupulse.rag.config.service;

import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.data.Chunk;
import com.example.edupulse.rag.config.exception.DocumentConflictException;
import com.example.edupulse.rag.config.exception.PdfReadException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

@Service
public class IngestionService {

    private static final int VERSION = 1;

    private final PdfExtractor extractor;
    private final TextCleaner cleaner;
    private final Chunker chunker;
    private final ChunkDocumentFactory factory;
    private final VectorStore vectorStore;
    private final DocumentRegistry registry;

    public IngestionService(PdfExtractor extractor, TextCleaner cleaner, Chunker chunker,
                            ChunkDocumentFactory factory, VectorStore vectorStore,
                            DocumentRegistry registry) {
        this.extractor = extractor;
        this.cleaner = cleaner;
        this.chunker = chunker;
        this.factory = factory;
        this.vectorStore = vectorStore;
        this.registry = registry;
    }

    @Transactional(rollbackFor = Exception.class)
    public IngestResult ingest(Path pdf) {
        String docId = factory.docId(pdf);
        registry.lock(docId);

        String fileName = pdf.getFileName().toString();
        registry.findSource(docId).ifPresent(source -> {
            if (!source.equals(fileName)) {
                throw new DocumentConflictException("doc_id '" + docId + "' already belongs to " + source);
            }
        });

        byte[] bytes = readBytes(pdf);
        String checksum = factory.checksum(bytes);

        Optional<String> known = registry.findChecksum(docId);
        if (known.isPresent() && known.get().equals(checksum)) {
            return new IngestResult(IngestStatus.SKIPPED_UNCHANGED, 0);
        }

        List<PdfPage> pages = extractor.extract(bytes).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
        List<Chunk> chunks = chunker.chunk(pages);
        if (chunks.isEmpty()) {
            throw new PdfReadException("No text could be extracted from " + fileName, null);
        }
        List<Document> documents = factory.toDocuments(pdf, VERSION, checksum, chunks);

        registry.deleteChunks(docId);
        vectorStore.add(documents);
        registry.save(docId, VERSION, checksum, fileName);

        IngestStatus status = known.isPresent() ? IngestStatus.UPDATED : IngestStatus.INGESTED;
        return new IngestResult(status, documents.size());
    }

    public List<Map<String, Object>> chunksOf(String fileName) {
        return registry.findChunks(factory.docId(Path.of(fileName)));
    }

    private byte[] readBytes(Path pdf) {
        try {
            return Files.readAllBytes(pdf);
        } catch (IOException e) {
            throw new PdfReadException("Cannot read " + pdf.getFileName(), e);
        }
    }
}

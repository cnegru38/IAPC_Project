package com.example.edupulse.rag.config.service;

import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.data.Chunk;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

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
                            ChunkDocumentFactory factory, VectorStore vectorStore, DocumentRegistry registry) {
        this.extractor = extractor;
        this.cleaner = cleaner;
        this.chunker = chunker;
        this.factory = factory;
        this.vectorStore = vectorStore;
        this.registry = registry;
    }

    public IngestResult ingest(Path pdf) {
        String docId = factory.docId(pdf);
        String checksum = factory.checksum(pdf);

        Optional<String> known = registry.findChecksum(docId);
        if (known.isPresent()) {
            IngestStatus status = known.get().equals(checksum)
                    ? IngestStatus.SKIPPED_UNCHANGED
                    : IngestStatus.REJECTED_CHANGED;
            return new IngestResult(status, 0);
        }

        List<PdfPage> pages = extractor.extract(pdf).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
        List<Chunk> chunks = chunker.chunk(pages);
        List<Document> documents = factory.toDocuments(pdf, VERSION, checksum, chunks);

        vectorStore.add(documents);
        registry.save(docId, VERSION, checksum, pdf.getFileName().toString());
        return new IngestResult(IngestStatus.INGESTED, documents.size());
    }

    public List<Map<String, Object>> chunksOf(String fileName) {
        return registry.findChunks(factory.docId(Path.of(fileName)));
    }
}

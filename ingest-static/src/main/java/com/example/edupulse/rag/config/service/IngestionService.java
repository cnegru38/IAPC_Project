package com.example.edupulse.rag.config.service;

import com.example.edupulse.rag.config.data.IngestResult;
import com.example.edupulse.rag.config.data.IngestStatus;
import com.example.edupulse.rag.config.data.PdfPage;
import com.example.edupulse.rag.config.data.Chunk;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
                            ChunkDocumentFactory factory, VectorStore vectorStore, DocumentRegistry registry) {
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
        String checksum = factory.checksum(pdf);

        Optional<String> known = registry.findChecksum(docId);
        if (known.isPresent() && known.get().equals(checksum)) {
            return new IngestResult(IngestStatus.SKIPPED_UNCHANGED, 0);
        }

        List<PdfPage> pages = extractor.extract(pdf).stream()
                .map(p -> new PdfPage(p.number(), cleaner.clean(p.text())))
                .toList();
        List<Chunk> chunks = chunker.chunk(pages);
        List<Document> documents = factory.toDocuments(pdf, VERSION, checksum, chunks);

        registry.deleteChunks(docId); // nothing to delete for a new file
        vectorStore.add(documents);
        registry.save(docId, VERSION, checksum, pdf.getFileName().toString());

        IngestStatus status = known.isPresent() ? IngestStatus.UPDATED : IngestStatus.INGESTED;
        return new IngestResult(status, documents.size());
    }

    public List<Map<String, Object>> chunksOf(String fileName) {
        return registry.findChunks(factory.docId(Path.of(fileName)));
    }

    public Map<String, String> checksums(Path pdf) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("file", factory.checksum(pdf));
        result.put("stored", registry.findChecksum(factory.docId(pdf)).orElse(null));
        return result;
    }
}

package com.example.edupulse.rag.config.service;

import com.example.edupulse.rag.config.data.Chunk;
import com.example.edupulse.rag.config.exception.PdfReadException;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ChunkDocumentFactory {

    /** stable id from the file name, without the extension: "pdf1.pdf" -> "pdf1". */
    public String docId(Path pdf) {
        String name = pdf.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** SHA-256 of the file bytes, as lowercase hex. */
    public String checksum(Path pdf) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(pdf));
            return HexFormat.of().formatHex(hash);
        } catch (IOException e) {
            throw new PdfReadException("Cannot read PDF for checksum: " + pdf, e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Same doc + version + chunk position always gives the same UUID, so re-inserting overwrites. */
    public String chunkId(String docId, int version, int chunkIndex) {
        String key = docId + ":" + version + ":" + chunkIndex;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public List<Document> toDocuments(Path pdf, int version, String checksum, List<Chunk> chunks) {
        String docId = docId(pdf);
        String source = pdf.getFileName().toString();
        return chunks.stream()
                .map(c -> Document.builder()
                        .id(chunkId(docId, version, c.index()))
                        .text(c.text())
                        .metadata(Map.of(
                                "doc_id", docId,
                                "version", version,
                                "source", source,
                                "page", c.startPage(),
                                "chunk_index", c.index(),
                                "checksum", checksum))
                        .build())
                .toList();
    }
}
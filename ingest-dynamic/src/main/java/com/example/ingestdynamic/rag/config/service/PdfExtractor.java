package com.example.ingestdynamic.rag.config.service;

import com.example.ingestdynamic.rag.config.data.PdfPage;
import com.example.ingestdynamic.rag.config.exception.PdfReadException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service
public class PdfExtractor {

    public List<PdfPage> extract(Path pdf) {
        try {
            return extract(Files.readAllBytes(pdf));
        } catch (IOException e) {
            throw new PdfReadException("Cannot read " + pdf.getFileName(), e);
        }
    }

    public List<PdfPage> extract(byte[] bytes) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(false);
            stripper.setLineSeparator("\n");

            List<PdfPage> pages = new ArrayList<>();
            for (int p = 1; p <= document.getNumberOfPages(); p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                pages.add(new PdfPage(p, stripper.getText(document)));
            }
            return pages;
        } catch (IOException e) {
            throw new PdfReadException("Cannot read PDF", e);
        }
    }
}
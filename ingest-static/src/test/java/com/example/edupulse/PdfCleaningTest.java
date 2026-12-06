package com.example.edupulse;

import com.example.edupulse.rag.config.service.PdfExtractor;
import com.example.edupulse.rag.config.service.TextCleaner;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class PdfCleaningTest {

    private static final Path DIR = Path.of("src/main/resources/edupulse/files");
    private final PdfExtractor extractor = new PdfExtractor();
    private final TextCleaner cleaner = new TextCleaner();

    private String cleaned(String file) {
        return extractor.extract(DIR.resolve(file)).stream()
                .map(p -> cleaner.clean(p.text()))
                .collect(Collectors.joining("\n"));
    }

    @Test
    void pagesAreExtractedSeparately() {
        assertEquals(2, extractor.extract(DIR.resolve("pdf1.pdf")).size());
        assertEquals(1, extractor.extract(DIR.resolve("pdf2.pdf")).size());
    }

    @Test
    void bulletsBecomeDashes() {
        String t = cleaned("pdf1.pdf");
        assertTrue(t.contains("- Short and stocky"));
        assertFalse(t.matches("(?s).*[\\uE000-\\uF8FF].*"));
    }

    @Test
    void columnsKeepReadingOrder() {
        String t = cleaned("pdf2.pdf");
        int endOfLeftColumn = t.indexOf("lead to health");
        int startOfRightColumn = t.indexOf("problems. High levels");

        assertTrue(endOfLeftColumn >= 0, "left column end not found");
        assertTrue(startOfRightColumn >= 0, "right column start not found");
        assertTrue(endOfLeftColumn < startOfRightColumn);
    }

    @Test
    void hyphenatedWordIsJoined() {
        assertTrue(cleaned("pdf2.pdf").contains("unwholesome"));
    }

    @Test
    void splitUrlIsRejoined() {
        assertTrue(cleaned("pdf2.pdf").contains("resources/gardening/growing-organic-potatoes/"));
    }

    @Test
    void tableRowsStayTogether() {
        assertTrue(cleaned("pdf3.pdf").contains("Bolero Sweet and crunchy"));
    }
}
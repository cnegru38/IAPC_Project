package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.service.MarkdownTextExtractor;
import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MarkdownExtractorTest {
    private final MarkdownTextExtractor extractor = new MarkdownTextExtractor();

    private String extract(String md) {
        return extractor.extract(md.getBytes(UTF_8));
    }

    @Test
    void removesImagesBadgesAndLinkAddressesButKeepsTheWords() {
        String text = extract("""
                # Title
                [![build](https://img.shields.io/x.svg)](https://ci.example.com)
                ![screenshot](shot.png)
                See the [install guide](https://example.com/install) for **details**.
                """);

        assertTrue(text.contains("Title"));
        assertTrue(text.contains("See the install guide for details."));
        assertFalse(text.contains("shields.io"));
        assertFalse(text.contains("shot.png"));
        assertFalse(text.contains("example.com"));
    }

    @Test
    void turnsTablesIntoPlainLines() {
        String text = extract("""
                | Command | Purpose |
                |---------|---------|
                | migrate | Updates the database |
                """);

        assertTrue(text.contains("Command, Purpose"));
        assertTrue(text.contains("migrate, Updates the database"));
        assertFalse(text.contains("---"));
        assertFalse(text.contains("|"));
    }

    @Test
    void keepsCodeBlockContentButDropsTheFences() {
        String text = extract("""
                Run:
                ```bash
                docker compose up -d
                ```
                """);

        assertTrue(text.contains("docker compose up -d"));
        assertFalse(text.contains("```"));
    }

    @Test
    void hortusfoxReadmeLosesItsMarkup() throws Exception {
        byte[] md = getClass().getResourceAsStream("/samples/hortusfox-README.md").readAllBytes();

        String text = extractor.extract(md);
        System.out.println("length = " + text.length());
        System.out.println(text.substring(0, 600));

        assertTrue(text.contains("HortusFox"));
        assertTrue(text.length() > 2000);
        assertFalse(text.contains("!["));
        assertFalse(text.contains("]("));
        assertFalse(text.contains("<img"));
        assertFalse(text.contains("shields.io"));
    }
}

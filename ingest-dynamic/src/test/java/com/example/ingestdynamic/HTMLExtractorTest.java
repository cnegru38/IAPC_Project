package com.example.ingestdynamic;

import com.example.ingestdynamic.rag.config.service.HtmlTextExtractor;
import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

public class HTMLExtractorTest {
    private final HtmlTextExtractor extractor = new HtmlTextExtractor();

    @Test
    void keepsArticleTextAndDropsMenusScriptsAndImages() {
        String html = """
                <html><body>
                  <nav>Projects Contests Log in</nav>
                  <article><h1>Title</h1><p>First paragraph.</p><img src="a.png" alt="photo">
                    <p>Second<br>line.</p><script>var x = 1;</script></article>
                  <footer>We use cookies</footer>
                </body></html>""";

        String text = extractor.extract(html.getBytes(UTF_8), "https://example.com/");

        assertTrue(text.contains("First paragraph."));
        assertTrue(text.contains("Second\nline."));
        assertFalse(text.contains("Log in"));
        assertFalse(text.contains("cookies"));
        assertFalse(text.contains("var x"));
        assertFalse(text.contains("photo"));
    }

    @Test
    void wikipediaSampleKeepsTheArticleAndDropsTheMarkup() throws Exception {
        byte[] html = getClass().getResourceAsStream("/samples/wikipedia.html").readAllBytes();

        String text = extractor.extract(html, "https://en.wikipedia.org/wiki/Tomato");

        assertTrue(text.contains("Solanum lycopersicum"));
        assertTrue(text.length() > 5000);
        assertFalse(text.contains("Jump to content"));
        assertFalse(text.contains("[edit]"));
        assertFalse(text.matches("(?s).*\\[\\d+\\].*"));   // no citation numbers like [12]
    }

    @Test
    void removesCookieBannersAndDivBasedMenusAndFooters() {
        String html = """
            <html><body>
              <div id="cookie-consent">We use cookies. Accept all</div>
              <div class="cookie-banner">Manage your cookie preferences</div>
              <div role="dialog">Subscribe to our newsletter</div>
              <div role="navigation">Home About Contact</div>
              <div class="site-footer">Copyright 2026 All rights reserved</div>
              <div class="content"><p>Tomatoes need six hours of sun.</p></div>
            </body></html>""";

        String text = extractor.extract(html.getBytes(UTF_8), "https://example.com/");

        assertEquals("Tomatoes need six hours of sun.", text);
    }

    @Test
    void aCookieClassOnTheBodyDoesNotEraseThePage() {
        String html = "<html><body class=\"cookie-consent-open\"><p>Real text.</p></body></html>";

        assertEquals("Real text.", extractor.extract(html.getBytes(UTF_8), "https://example.com/"));
    }
}

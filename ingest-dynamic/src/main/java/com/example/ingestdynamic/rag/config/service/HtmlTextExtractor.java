package com.example.ingestdynamic.rag.config.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Set;

@Component
public class HtmlTextExtractor {

    // text only: drop scripts, menus, cookie banners and everything that is not words
    private static final String REMOVED = "script, style, noscript, svg, nav, header, footer, aside, "
            + "form, button, img, picture, source, video, audio, iframe, canvas, "
            + "sup.reference, .mw-editsection, .navbox, .reflist, .printfooter, #toc, "
            + "ol.references, .mw-references-wrap, .refbegin, "
            + "[role=navigation], [role=banner], [role=contentinfo], [role=dialog], [aria-modal=true], "
            + "[class*=cookie], [id*=cookie], [class*=consent], [id*=consent], [class*=gdpr], [id*=gdpr], "
            + "[class*=footer], [id*=footer], [class*=breadcrumb], [class*=sidebar]";

    private static final Set<String> BLOCKS = Set.of("p", "div", "section", "article", "h1", "h2", "h3",
            "h4", "h5", "h6", "li", "ul", "ol", "pre", "blockquote", "table", "tr");

    public String extract(byte[] html, String url) {
        Document doc;
        try {
            doc = Jsoup.parse(new ByteArrayInputStream(html), null, url);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        Element root = doc.selectFirst("#mw-content-text");
        if (root == null) root = doc.selectFirst("article");
        if (root == null) root = doc.selectFirst("main");
        if (root == null) root = doc.body();

        for (Element junk : root.select(REMOVED)) {
            if (junk != root) junk.remove();
        }

        StringBuilder out = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode t) {
                    out.append(t.text());
                } else if (node instanceof Element e) {
                    if ("br".equals(e.normalName())) out.append('\n');
                    else if (BLOCKS.contains(e.normalName())) out.append("\n\n");
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element e && BLOCKS.contains(e.normalName())) out.append("\n\n");
            }
        }, root);

        return out.toString()
                .replaceAll("[ \\t]+", " ")
                .replaceAll("(?m)^ +| +$", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}

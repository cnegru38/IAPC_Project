package com.example.ingestdynamic.rag.config.service;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class MarkdownTextExtractor {

    public String extract(byte[] bytes) {
        String md = new String(bytes, StandardCharsets.UTF_8).replace("\r\n", "\n");

        md = md.replaceAll("(?s)<!--.*?-->", "");                    // HTML comments
        md = md.replaceAll("(?m)^\\s*(```|~~~).*$", "");              // fence lines (the code inside stays)
        md = md.replaceAll("<(https?://[^>]+)>", "$1");               // <https://...> keeps the address
        md = md.replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "");          // images and badges
        md = md.replaceAll("!\\[[^\\]]*\\]\\[[^\\]]*\\]", "");        // reference-style images
        md = md.replaceAll("(?m)^\\s*\\[[^\\]]+\\]:\\s*\\S+.*$", ""); // [ref]: url definitions
        md = md.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");       // [text](url) -> text
        md = md.replaceAll("</?[a-zA-Z][^>]*>", "");                  // leftover HTML tags

        StringBuilder out = new StringBuilder();
        for (String line : md.split("\n", -1)) {
            out.append(cleanLine(line)).append('\n');
        }

        return out.toString()
                .replaceAll("[ \\t]+", " ")
                .replaceAll("(?m)^ +| +$", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String cleanLine(String line) {
        if (line.matches("\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)*\\|?\\s*")) {
            return "";                                                // table separator row
        }
        if (line.trim().startsWith("|")) {                            // table row -> "a, b, c"
            line = line.trim().replaceAll("^\\||\\|$", "").replaceAll("\\s*\\|\\s*", ", ");
        }
        line = line.replaceAll("^\\s{0,3}#{1,6}\\s+", "");            // headings
        line = line.replaceAll("^\\s*[*+-]\\s+", "- ");               // bullets
        line = line.replaceAll("^\\s*>\\s?", "");                     // quotes
        line = line.replaceAll("(\\*\\*|__)(.+?)\\1", "$2");          // bold
        line = line.replaceAll("(?<!\\*)\\*(?![\\s*])([^*]+?)\\*(?!\\*)", "$1"); // italic
        line = line.replaceAll("`([^`]+)`", "$1");                    // inline code
        return line;
    }
}

package com.example.edupulse.rag.config.service;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class TextCleaner {

    // NOTE: these only cover the edge cases found in our specific dataset (pdf examples)

    // bullet drawn with a private-use glyph (Symbol font) at the start of a line
    private static final Pattern BULLET = Pattern.compile("(?m)^[ \\t]*[\\uE000-\\uF8FF][ \\t]*");
    private static final Pattern PRIVATE_USE = Pattern.compile("[\\uE000-\\uF8FF]");
    // "un-\nwholesome" -> "unwholesome"
    private static final Pattern HYPHEN_BREAK = Pattern.compile("(\\p{L})-\\n(\\p{Ll})");
    // "http://x/gard\nening/y" -> one URL (next line is a single token)
    private static final Pattern URL_BREAK = Pattern.compile("(?m)(https?://\\S+)\\n(\\S+)$");

    public String clean(String raw) {
        String text = raw.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        text = BULLET.matcher(text).replaceAll("- ");
        text = PRIVATE_USE.matcher(text).replaceAll("");
        text = text.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .collect(Collectors.joining("\n"));
        text = HYPHEN_BREAK.matcher(text).replaceAll("$1$2");
        text = URL_BREAK.matcher(text).replaceAll("$1$2");
        return text;
    }
}
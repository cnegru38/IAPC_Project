package com.example.ingestdynamic.rag.config.service;

import com.example.ingestdynamic.rag.config.data.Chunk;
import com.example.ingestdynamic.rag.config.data.ChunkingProperties;
import com.example.ingestdynamic.rag.config.data.PdfPage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class Chunker {

    private static final Pattern SENTENCE_END =
            Pattern.compile("(?<=[.!?])\\s+(?=[\\p{Lu}\"“(\\d])");

    /** All pages as one text, remembering where each page starts. */
    private record JoinedPages(String text, List<Integer> starts, List<Integer> numbers) {
        int pageAt(int offset) {
            int page = numbers.get(0);
            for (int i = 0; i < starts.size(); i++) {
                if (starts.get(i) <= offset) page = numbers.get(i);
            }
            return page;
        }
    }

    private record Sentence(String text, int page) {}

    private final ChunkingProperties props;

    public Chunker(ChunkingProperties props) {
        this.props = props;
    }

    /** Takes pages that are already cleaned. */
    public List<Chunk> chunk(List<PdfPage> pages) {
        if (pages.isEmpty()) return List.of();
        return groupIntoChunks(splitSentences(joinPages(pages)));
    }

    // 1. join the pages, so a sentence that crosses a page break stays in one piece
    private JoinedPages joinPages(List<PdfPage> pages) {
        StringBuilder text = new StringBuilder();
        List<Integer> starts = new ArrayList<>();
        List<Integer> numbers = new ArrayList<>();
        for (PdfPage page : pages) {
            starts.add(text.length());
            numbers.add(page.number());
            text.append(page.text()).append('\n');
        }
        return new JoinedPages(text.toString(), starts, numbers);
    }

    // 2. cut the text into sentences with the SENTENCE_END regex
    private List<Sentence> splitSentences(JoinedPages joined) {
        List<Sentence> sentences = new ArrayList<>();
        Matcher m = SENTENCE_END.matcher(joined.text());
        int start = 0;
        while (m.find()) {
            addSentence(sentences, joined, start, m.start());
            start = m.end();
        }
        addSentence(sentences, joined, start, joined.text().length());
        return sentences;
    }

    private void addSentence(List<Sentence> sentences, JoinedPages joined, int start, int end) {
        String raw = joined.text().substring(start, end);
        String text = raw.strip();
        if (text.isEmpty()) return;
        int firstChar = start + (raw.length() - raw.stripLeading().length());   // skip leading whitespace
        sentences.add(new Sentence(text, joined.pageAt(firstChar)));
    }

    // 3. go through the sentences from the top, filling one chunk at a time
    private List<Chunk> groupIntoChunks(List<Sentence> sentences) {
        List<Chunk> chunks = new ArrayList<>();
        List<Sentence> current = new ArrayList<>();

        for (Sentence next : sentences) {
            if (!current.isEmpty() && lengthWith(current, next) > props.chunkSize()) {
                chunks.add(toChunk(chunks.size(), current));   // chunk is full: seal it
                current = overlapFrom(current);                 // the next one starts with the last N sentences
                while (!current.isEmpty() && lengthWith(current, next) > props.chunkSize()) {
                    current.remove(0);                          // the overlap must leave room for `next`
                }
            }
            current.add(next);   // a sentence bigger than chunkSize ends up alone: kept as an oversized chunk
        }
        if (!current.isEmpty()) {
            chunks.add(toChunk(chunks.size(), current));
        }
        return chunks;
    }

    private List<Sentence> overlapFrom(List<Sentence> current) {
        int n = props.overlapSentences();
        return new ArrayList<>(current.subList(Math.max(0, current.size() - n), current.size()));
    }

    /** Length of the chunk if `next` were added (sentences are joined by one line break). */
    private int lengthWith(List<Sentence> current, Sentence next) {
        int length = next.text().length();
        for (Sentence s : current) length += s.text().length() + 1;
        return length;
    }

    private Chunk toChunk(int index, List<Sentence> sentences) {
        String text = sentences.stream().map(Sentence::text).collect(Collectors.joining("\n"));
        return new Chunk(index, sentences.get(0).page(), text);
    }
}

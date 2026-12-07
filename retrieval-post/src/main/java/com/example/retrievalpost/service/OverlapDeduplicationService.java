package com.example.retrievalpost.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

@Service
public class OverlapDeduplicationService {

    public record Merge(
            String text,
            int removedWords
    ) {
    }

    public Merge merge(
            String left,
            String right) {

        String a = normalize(left);

        String b = normalize(right);

        if (a.isEmpty()) {
            return new Merge(b, 0);
        }

        if (b.isEmpty()) {
            return new Merge(a, 0);
        }

        String[] x = a.split(" ");
        String[] y = b.split(" ");

        List<String> sequence =
                new ArrayList<>(Arrays.asList(y));

        sequence.add(null);

        sequence.addAll(
                Arrays.asList(x).subList(
                        Math.max(0, x.length - y.length),
                        x.length
                )
        );

        int[] pi = new int[sequence.size()];

        for (int i = 1;
             i < sequence.size();
             i++) {

            int k = pi[i - 1];

            while (k > 0
                    && !Objects.equals(
                    sequence.get(i),
                    sequence.get(k)
            )) {

                k = pi[k - 1];
            }

            if (Objects.equals(
                    sequence.get(i),
                    sequence.get(k))) {

                k++;
            }

            pi[i] = k;
        }

        int overlap = pi[pi.length - 1];

        String remainder = String.join(
                " ",
                Arrays.copyOfRange(
                        y,
                        overlap,
                        y.length
                )
        );

        String mergedText = remainder.isEmpty()
                ? a
                : a + " " + remainder;

        return new Merge(
                mergedText,
                overlap
        );
    }

    public String normalize(String text) {

        return text == null
                ? ""
                : text.replaceAll(
                "(?U)\\s+",
                " "
        ).strip();
    }
}
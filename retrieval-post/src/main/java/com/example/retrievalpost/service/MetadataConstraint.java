package com.example.retrievalpost.service;

import com.example.retrievalpost.model.Candidate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

@Component
public class MetadataConstraint {

    private final ObjectMapper mapper =
            new ObjectMapper();

    private static final Set<String> NUMERIC =
            Set.of(
                    "page",
                    "version",
                    "chunk_index"
            );

    private static final Set<String> STRINGS =
            Set.of(
                    "doc_id",
                    "source",
                    "checksum"
            );

    public Predicate<Candidate> fromValidatedJson(
            String filter) {

        if (filter == null || filter.isBlank()) {
            return c -> true;
        }

        try {

            return compile(
                    mapper.readTree(filter)
            );

        } catch (Exception ex) {

            throw new UpstreamException(
                    502,
                    "Could not interpret the "
                            + "validated metadata constraint"
            );
        }
    }

    private Predicate<Candidate> compile(
            JsonNode node) {

        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException();
        }

        if (node.has("logic")) {

            String logic =
                    node.path("logic").asText();

            if (!Set.of("AND", "OR").contains(logic)
                    || !node.path("filters").isArray()) {

                throw new IllegalArgumentException();
            }

            List<Predicate<Candidate>> children =
                    new ArrayList<>();

            node.path("filters").forEach(
                    n -> children.add(compile(n))
            );

            if (children.size() < 2) {
                throw new IllegalArgumentException();
            }

            return c -> logic.equals("AND")
                    ? children.stream()
                    .allMatch(p -> p.test(c))
                    : children.stream()
                    .anyMatch(p -> p.test(c));
        }

        String field = node.path("field").asText();

        String op = node.path("op").asText();

        JsonNode value = node.path("value");

        if (NUMERIC.contains(field)
                && value.isIntegralNumber()
                && Set.of(
                "eq", "ne", "gt",
                "gte", "lt", "lte"
        ).contains(op)) {

            BigDecimal expected =
                    value.decimalValue();

            return c -> {

                Object actual =
                        c.metadata().get(field);

                if (!(actual instanceof Number)) {
                    return false;
                }

                int cmp = new BigDecimal(
                        actual.toString()
                ).compareTo(expected);

                return switch (op) {

                    case "eq" -> cmp == 0;
                    case "ne" -> cmp != 0;
                    case "gt" -> cmp > 0;
                    case "gte" -> cmp >= 0;
                    case "lt" -> cmp < 0;
                    case "lte" -> cmp <= 0;

                    default -> false;
                };
            };
        }

        if (STRINGS.contains(field)
                && value.isTextual()
                && Set.of("eq", "ne").contains(op)) {

            return c -> {

                Object actual =
                        c.metadata().get(field);

                return actual instanceof String s
                        && (
                        op.equals("eq")
                                == s.equals(value.asText())
                );
            };
        }

        throw new IllegalArgumentException(
                "Unsupported constraint"
        );
    }
}
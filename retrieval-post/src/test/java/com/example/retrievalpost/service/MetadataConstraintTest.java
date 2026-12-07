package com.example.retrievalpost.service;

import com.example.retrievalpost.model.Candidate;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetadataConstraintTest {

    private final MetadataConstraint service =
            new MetadataConstraint();

    @Test
    void nestedFilter() {

        String filter = """
                {
                  "logic":"AND",
                  "filters":[
                    {
                      "field":"page",
                      "op":"gte",
                      "value":2
                    },
                    {
                      "logic":"OR",
                      "filters":[
                        {
                          "field":"source",
                          "op":"eq",
                          "value":"a.pdf"
                        },
                        {
                          "field":"source",
                          "op":"eq",
                          "value":"b.pdf"
                        }
                      ]
                    }
                  ]
                }
                """;

        var predicate =
                service.fromValidatedJson(filter);

        assertTrue(
                predicate.test(
                        new Candidate(
                                "a",
                                "x",
                                Map.of(
                                        "page", 2,
                                        "source", "b.pdf"
                                ),
                                null
                        )
                )
        );

        assertFalse(
                predicate.test(
                        new Candidate(
                                "a",
                                "x",
                                Map.of(
                                        "page", 1,
                                        "source", "b.pdf"
                                ),
                                null
                        )
                )
        );

        assertFalse(
                predicate.test(
                        new Candidate(
                                "a",
                                "x",
                                Map.of(
                                        "page", 2,
                                        "source", "c.pdf"
                                ),
                                null
                        )
                )
        );
    }
}
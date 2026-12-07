package com.example.retrievalpost.service;

import com.example.retrievalpost.model.*;
import com.example.retrievalpost.repository.ChunkRepository;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class NeighborStitchingService {

    private static final Logger LOG =
            LoggerFactory.getLogger(
                    NeighborStitchingService.class
            );

    private final ChunkRepository repository;

    private final OverlapDeduplicationService overlap;

    private final TokenBudgetService tokens;

    private final MetadataConstraint constraints;

    private final int window;

    private final int budget;

    public NeighborStitchingService(
            ChunkRepository repository,
            OverlapDeduplicationService overlap,
            TokenBudgetService tokens,
            MetadataConstraint constraints,

            @Value("${app.stitching.neighbor-window:1}")
            int window,

            @Value("${app.stitching.token-budget:2000}")
            int budget) {

        if (window < 0
                || window > 5
                || budget < 1
                || budget > 100000) {

            throw new IllegalArgumentException(
                    "Invalid stitching limits"
            );
        }

        this.repository = repository;
        this.overlap = overlap;
        this.tokens = tokens;
        this.constraints = constraints;
        this.window = window;
        this.budget = budget;
    }

    private record Plan(
            Candidate anchor,
            ChunkIdentity identity,
            Map<Integer, Candidate> neighbors
    ) {
    }

    private record Merged(
            String text,
            int removed
    ) {
    }

    public StitchingResult stitch(
            List<RankedCandidate> ranked,
            String validatedFilter) {

        Predicate<Candidate> allowed =
                constraints.fromValidatedJson(
                        validatedFilter
                );

        List<Plan> plans = new ArrayList<>();

        Set<ChunkIdentity> anchors =
                new HashSet<>();

        for (var hit : ranked) {

            Candidate anchor = hit.candidate();

            ChunkIdentity key =
                    ChunkIdentity.from(anchor);

            if (!allowed.test(anchor)) {
                continue;
            }

            anchors.add(key);

            Map<Integer, Candidate> neighbors =
                    new HashMap<>();

            for (Candidate n :
                    repository.neighbors(key, window)) {

                ChunkIdentity nk =
                        ChunkIdentity.from(n);

                if (key.sameDocument(nk)
                        && nk.index() != key.index()
                        && allowed.test(n)) {

                    neighbors.putIfAbsent(
                            nk.index(),
                            n
                    );
                }
            }

            plans.add(
                    new Plan(
                            anchor,
                            key,
                            neighbors
                    )
            );
        }

        StitchingResult result;

        try {

            result = assemble(
                    plans,
                    anchors,
                    tokens::count,
                    "llama3-tokenizer"
            );

        } catch (TokenBudgetService.Unavailable ex) {

            LOG.warn(
                    "Tokenizer unavailable; rebuilding "
                            + "context with conservative UTF-8 byte bound"
            );

            result = assemble(
                    plans,
                    anchors,
                    tokens::conservativeCount,
                    "utf8-byte-upper-bound"
            );
        }

        LOG.info(
                "Stitched blocks={} count={} budget={} "
                        + "method={} skippedAnchors={}",
                result.contexts().size(),
                result.tokenCount(),
                budget,
                result.countingMethod(),
                result.skippedAnchors()
        );

        return result;
    }

    private StitchingResult assemble(
            List<Plan> plans,
            Set<ChunkIdentity> anchors,
            ToIntFunction<String> count,
            String method) {

        List<StitchedContext> contexts =
                new ArrayList<>();

        Set<ChunkIdentity> used =
                new HashSet<>();

        String all = "";

        int skipped = 0;

        List<Plan> accepted =
                new ArrayList<>();

        List<TreeMap<Integer, Candidate>> groups =
                new ArrayList<>();

        // Reserve budget for the ranked anchors.

        for (Plan p : plans) {

            if (used.contains(p.identity())) {
                continue;
            }

            String text = overlap.normalize(
                    p.anchor().text()
            );

            if (text.isEmpty()
                    || count.applyAsInt(
                    join(all, text)
            ) > budget) {

                skipped++;
                continue;
            }

            var group =
                    new TreeMap<Integer, Candidate>();

            group.put(
                    p.identity().index(),
                    p.anchor()
            );

            groups.add(group);

            accepted.add(p);

            used.add(p.identity());

            all = join(all, text);
        }

        // Add neighboring chunks within the budget.

        for (int g = 0;
             g < accepted.size();
             g++) {

            Plan p = accepted.get(g);

            var group = groups.get(g);

            for (int direction : new int[]{-1, 1}) {

                for (int distance = 1;
                     distance <= window;
                     distance++) {

                    long index =
                            (long) p.identity().index()
                                    + direction * distance;

                    if (index < 0
                            || index > Integer.MAX_VALUE) {

                        break;
                    }

                    Candidate neighbor =
                            p.neighbors().get((int) index);

                    if (neighbor == null) {
                        break;
                    }

                    ChunkIdentity nk =
                            ChunkIdentity.from(neighbor);

                    if (anchors.contains(nk)
                            || used.contains(nk)) {

                        break;
                    }

                    group.put((int) index, neighbor);

                    if (count.applyAsInt(
                            allText(groups)
                    ) > budget) {

                        group.remove((int) index);

                        break;
                    }

                    used.add(nk);
                }
            }
        }

        // Merge contiguous groups from the same document.

        for (int i = 0;
             i < groups.size();
             i++) {

            for (int k = i + 1;
                 k < groups.size();) {

                var a = groups.get(i);

                var b = groups.get(k);

                boolean touching =
                        (long) a.lastKey() + 1
                                == b.firstKey()
                                || (long) b.lastKey() + 1
                                == a.firstKey();

                if (touching
                        && accepted.get(i)
                        .identity()
                        .sameDocument(
                                accepted.get(k).identity()
                        )) {

                    var combined =
                            new TreeMap<Integer, Candidate>(a);

                    combined.putAll(b);

                    groups.set(i, combined);

                    groups.remove(k);

                    if (count.applyAsInt(
                            allText(groups)
                    ) <= budget) {

                        accepted.remove(k);

                        k = i + 1;

                    } else {

                        groups.set(i, a);

                        groups.add(k, b);

                        k++;
                    }

                } else {

                    k++;
                }
            }
        }

        // Build the final response.

        for (int g = 0;
             g < groups.size();
             g++) {

            Plan p = accepted.get(g);

            var group = groups.get(g);

            Merged m = merge(group);

            contexts.add(
                    new StitchedContext(
                            p.identity().docId(),
                            p.identity().source(),
                            p.identity().version(),
                            p.identity().index(),
                            List.copyOf(group.keySet()),
                            m.removed(),
                            m.text()
                    )
            );
        }

        String finalText = allText(groups);

        int finalCount =
                count.applyAsInt(finalText);

        if (finalCount > budget) {

            throw new IllegalStateException(
                    "Token budget exceeded"
            );
        }

        return new StitchingResult(
                List.copyOf(contexts),
                finalCount,
                budget,
                method,
                skipped,
                finalText
        );
    }

    private String allText(
            List<TreeMap<Integer, Candidate>> groups) {

        return String.join(
                "\n\n",
                groups.stream()
                        .map(g -> merge(g).text())
                        .toList()
        );
    }

    private Merged merge(
            TreeMap<Integer, Candidate> group) {

        String text = "";

        int removed = 0;

        for (Candidate c : group.values()) {

            var m = overlap.merge(
                    text,
                    c.text()
            );

            text = m.text();

            removed += m.removedWords();
        }

        return new Merged(text, removed);
    }

    private static String join(
            String left,
            String right) {

        return left.isEmpty()
                ? right
                : left + "\n\n" + right;
    }
}
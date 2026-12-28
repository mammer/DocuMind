package com.mammer.documind.rag;

import com.mammer.documind.rag.Retriever.Passage;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal rank fusion: a chunk scores {@code 1 / (K + rank)} in every list that contains it, and the scores add up.
 * Only positions count, so cosine similarities and full-text ranks never have to be put on a common scale.
 */
final class RankFusion {

    /** The commonly used constant; I did not tune it on the evaluation set. */
    static final int K = 60;

    private RankFusion() {
    }

    /** Merges best-first lists into one. On equal scores, the chunk seen first (earlier list) stays first. */
    static List<Passage> fuse(List<List<Passage>> rankings, int limit) {
        Map<String, Passage> byChunk = new LinkedHashMap<>();
        for (var ranking : rankings) {
            for (int i = 0; i < ranking.size(); i++) {
                byChunk.merge(ranking.get(i).chunkId(), ranking.get(i).withScore(1.0 / (K + i + 1)),
                        (a, b) -> a.withScore(a.score() + b.score()));
            }
        }
        return byChunk.values().stream()
                .sorted(Comparator.comparingDouble(Passage::score).reversed())
                .limit(limit)
                .toList();
    }
}

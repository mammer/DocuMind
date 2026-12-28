package com.mammer.documind.rag;

import com.mammer.documind.rag.Retriever.Passage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RankFusionTest {

    @Test
    void aChunkInBothListsBeatsTheTopOfASingleList() {
        var fused = RankFusion.fuse(List.of(ranking("a", "both"), ranking("b", "both")), 4);

        assertThat(ids(fused)).containsExactly("both", "a", "b");
        assertThat(fused.getFirst().score()).isCloseTo(2.0 / (RankFusion.K + 2), within(1e-12));
    }

    @Test
    void theOriginalScoresDoNotMatterOnlyThePositions() {
        var hugeScores = List.of(passage("a", 900), passage("b", 800));
        var tinyScores = List.of(passage("b", 0.02), passage("c", 0.01));

        assertThat(ids(RankFusion.fuse(List.of(hugeScores, tinyScores), 4))).containsExactly("b", "a", "c");
    }

    @Test
    void anEmptyListLeavesTheOtherOneInOrder() {
        assertThat(ids(RankFusion.fuse(List.of(List.of(), ranking("a", "b", "c")), 4))).containsExactly("a", "b", "c");
        assertThat(RankFusion.fuse(List.of(List.of(), List.of()), 4)).isEmpty();
    }

    @Test
    void returnsAtMostTheLimit() {
        assertThat(ids(RankFusion.fuse(List.of(ranking("a", "b", "c")), 2))).containsExactly("a", "b");
    }

    private static List<Passage> ranking(String... ids) {
        return List.of(ids).stream().map(id -> passage(id, 0.5)).toList();
    }

    private static Passage passage(String id, double score) {
        return new Passage(id, 1L, "title", "text", score);
    }

    private static List<String> ids(List<Passage> passages) {
        return passages.stream().map(Passage::chunkId).toList();
    }
}

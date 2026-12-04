package com.mammer.documind.rag;

import com.mammer.documind.IntegrationTest;
import com.mammer.documind.auth.AppUserRepository;
import com.mammer.documind.knowledge.KnowledgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Retrieval quality on the fixed evaluation set, with the deterministic {@code FakeEmbeddingModel}.
 * Same input, same embeddings, same numbers on every run, so the thresholds below act as a regression guard
 * for chunking, top-k, the similarity threshold and the knowledge-base filter.
 * <p>
 * The thresholds are the measured baseline itself (14/24 overall, 12/16 on lexical questions), not a rounded-down
 * value: nothing here is random, so losing a single question means the retrieval code changed behaviour. When a
 * change improves the numbers, raise the thresholds in the same commit. The fake model only matches shared words,
 * so paraphrased questions are expected to score low here; they are what the real-embedding run is for
 * ({@code OllamaRetrievalEvaluationTest}).
 */
@IntegrationTest
class RetrievalEvaluationTest {

    static final double MIN_HIT_RATE = 14 / 24.0;
    static final double MIN_LEXICAL_HIT_RATE = 12 / 16.0;

    @Autowired
    AppUserRepository users;

    @Autowired
    KnowledgeService knowledge;

    @Autowired
    Retriever retriever;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void evaluationSetIsWellFormed() {
        var set = RetrievalEvaluation.load();
        var keys = new HashSet<String>();
        set.documents().forEach(d -> assertThat(keys.add(d.key())).as("duplicate key %s", d.key()).isTrue());

        assertThat(set.questions()).isNotEmpty();
        assertThat(set.questions()).allSatisfy(q -> {
            assertThat(keys).as("expected document of: %s", q.question()).contains(q.expected());
            assertThat(q.kind()).isIn("lexical", "paraphrase");
        });
        // Every document is the answer to at least one question, so none is only a distractor by accident.
        assertThat(set.questions().stream().map(RetrievalEvaluation.EvalQuestion::expected)).containsAll(keys);
    }

    @Test
    void retrievalHitRateStaysAboveTheBaseline() {
        var report = RetrievalEvaluation.run("fake-embeddings", RetrievalEvaluation.load(), users, knowledge, retriever, jdbc);

        assertThat(report.hitRate()).as("hit@%d over all questions%n%s", Retriever.TOP_K, report.toMarkdown())
                .isGreaterThanOrEqualTo(MIN_HIT_RATE);
        assertThat(report.hitRate("lexical")).as("hit@%d on lexical questions%n%s", Retriever.TOP_K, report.toMarkdown())
                .isGreaterThanOrEqualTo(MIN_LEXICAL_HIT_RATE);
    }
}

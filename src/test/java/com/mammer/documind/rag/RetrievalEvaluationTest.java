package com.mammer.documind.rag;

import com.mammer.documind.IntegrationTest;
import com.mammer.documind.auth.AppUserRepository;
import com.mammer.documind.knowledge.KnowledgeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashSet;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Retrieval quality on the fixed evaluation set, with the deterministic {@code FakeEmbeddingModel}.
 * Same input, same embeddings, same numbers on every run, so the thresholds below act as a regression guard
 * for chunking, top-k, the similarity threshold, the keyword ranking, the fusion and the knowledge-base filter.
 * <p>
 * The thresholds are the measured baseline of each search mode itself, not a rounded-down value: nothing here is
 * random, so losing a single question means the retrieval code changed behaviour. When a change improves the
 * numbers, raise the thresholds in the same commit. The fake model only matches shared words, so these numbers say
 * little about semantic search; that is what the real-embedding run is for ({@code OllamaRetrievalEvaluationTest}).
 */
@IntegrationTest
class RetrievalEvaluationTest {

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

    @ParameterizedTest
    @CsvSource({"VECTOR, 14, 12", "KEYWORD, 23, 16", "HYBRID, 23, 16"})
    void retrievalHitRateStaysAboveTheBaseline(Retriever.Mode mode, int minHits, int minLexicalHits) {
        var report = RetrievalEvaluation.run("fake-embeddings-" + mode.name().toLowerCase(Locale.ROOT),
                RetrievalEvaluation.load(), users, knowledge, retriever, mode, jdbc);

        assertThat(report.hits()).as("hits@%d over all questions%n%s", Retriever.TOP_K, report.toMarkdown())
                .isGreaterThanOrEqualTo(minHits);
        assertThat(report.ofKind("lexical").stream().filter(RetrievalEvaluation.Outcome::hit).count())
                .as("hits@%d on lexical questions%n%s", Retriever.TOP_K, report.toMarkdown())
                .isGreaterThanOrEqualTo(minLexicalHits);
    }
}

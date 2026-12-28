package com.mammer.documind.rag;

import com.mammer.documind.FakeChatModel;
import com.mammer.documind.TestcontainersConfiguration;
import com.mammer.documind.auth.AppUserRepository;
import com.mammer.documind.knowledge.KnowledgeService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The same evaluation set with the real embedding model ({@code nomic-embed-text} through Ollama).
 * Not part of {@code ./mvnw verify}: it needs a running Ollama with the model pulled, and real embeddings can shift
 * slightly between model or Ollama versions. Run it with:
 * <pre>
 * ollama pull nomic-embed-text
 * ./mvnw test -Prag-eval-ollama
 * </pre>
 * Postgres still comes from Testcontainers; only the chat model is faked (retrieval never calls it).
 * Each search mode writes its report to {@code target/rag-eval/ollama-nomic-embed-text-<mode>.md}.
 */
@Tag("ollama")
@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import({TestcontainersConfiguration.class, OllamaRetrievalEvaluationTest.FakeChat.class})
class OllamaRetrievalEvaluationTest {

    /**
     * A floor rather than a baseline: real embeddings are not bit-for-bit reproducible across versions, and this
     * run is a measurement first. With a semantic model, 3 out of 4 questions should find their document,
     * paraphrases included; anything lower means the setup (model, chunking, similarity threshold) needs a look.
     */
    static final double MIN_HIT_RATE = 0.75;

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeChat {
        @Bean
        FakeChatModel fakeChatModel() {
            return new FakeChatModel();
        }
    }

    @Autowired
    AppUserRepository users;

    @Autowired
    KnowledgeService knowledge;

    @Autowired
    Retriever retriever;

    @Autowired
    JdbcTemplate jdbc;

    @ParameterizedTest
    @EnumSource(Retriever.Mode.class)
    void retrievalHitRateWithRealEmbeddings(Retriever.Mode mode) {
        var report = RetrievalEvaluation.run("ollama-nomic-embed-text-" + mode.name().toLowerCase(Locale.ROOT),
                RetrievalEvaluation.load(), users, knowledge, retriever, mode, jdbc);

        assertThat(report.hitRate()).as("hit@%d over all questions%n%s", Retriever.TOP_K, report.toMarkdown())
                .isGreaterThanOrEqualTo(MIN_HIT_RATE);
    }
}

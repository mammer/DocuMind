package com.mammer.documind.rag;

import com.mammer.documind.IntegrationTest;
import com.mammer.documind.rag.Retriever.Passage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** Chunks are indexed directly, with ids far above anything the other tests create in the shared database. */
@IntegrationTest
class KeywordSearchTest {

    private static final AtomicLong IDS = new AtomicLong(1_000_000);

    @Autowired
    DocumentIndexer indexer;

    @Autowired
    KeywordSearch keywordSearch;

    long kb;

    @BeforeEach
    void freshKnowledgeBase() {
        kb = IDS.incrementAndGet();
    }

    @Test
    void findsTheDocumentThatContainsAnExactCode() {
        add(kb, "Payments", "Error PX4417 means the card issuer did not answer. Try the payment again later.");
        add(kb, "Refunds", "An error during a refund is shown to the operator, who can try the refund again later.");

        var results = keywordSearch.search(kb, "What does error PX4417 mean?", 4);

        assertThat(titles(results)).startsWith("Payments");
    }

    @Test
    void matchesOtherFormsOfAWord() {
        add(kb, "Retries", "Failed calls are retried three times.");

        assertThat(titles(keywordSearch.search(kb, "retrying a call", 4))).containsExactly("Retries");
    }

    @Test
    void onlySearchesTheGivenKnowledgeBase() {
        var other = IDS.incrementAndGet();
        add(other, "Theirs", "The secret codeword is marmalade.");
        add(kb, "Mine", "Nothing to see in this document.");

        assertThat(keywordSearch.search(kb, "marmalade codeword", 4)).isEmpty();
        assertThat(titles(keywordSearch.search(other, "marmalade codeword", 4))).containsExactly("Theirs");
    }

    @Test
    void equalRanksComeBackInDocumentOrder() {
        for (int i = 1; i <= 6; i++) {
            add(kb, "Copy " + i, "The deadline is Friday.");
        }

        assertThat(titles(keywordSearch.search(kb, "deadline", 4))).containsExactly("Copy 1", "Copy 2", "Copy 3", "Copy 4");
    }

    @Test
    void aQuestionOfOnlyStopWordsMatchesNothing() {
        add(kb, "Notes", "What is this and who is it for?");

        assertThat(keywordSearch.search(kb, "what is it?", 4)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"it's a 'quoted' & | ! ( <-> :* question", "https://example.com/a?b=1&c=2 \\ '", "'); drop table vector_store; --", "&", ""})
    void anyInputIsSafeToSearchWith(String question) {
        add(kb, "Notes", "Some text.");

        assertThatCode(() -> keywordSearch.search(kb, question, 4)).doesNotThrowAnyException();
    }

    private void add(long knowledgeBaseId, String title, String content) {
        indexer.index(knowledgeBaseId, IDS.incrementAndGet(), title, content);
    }

    private static List<String> titles(List<Passage> passages) {
        return passages.stream().map(Passage::title).toList();
    }
}

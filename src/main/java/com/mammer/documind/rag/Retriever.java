package com.mammer.documind.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class Retriever {

    public enum Mode { VECTOR, KEYWORD, HYBRID }

    /** One retrieved chunk. The score only orders the results of one search; its scale depends on the mode. */
    public record Passage(String chunkId, Long documentId, String title, String text, double score) {

        Passage withScore(double newScore) {
            return new Passage(chunkId, documentId, title, text, newScore);
        }
    }

    static final int TOP_K = 4;
    static final double MIN_SIMILARITY = 0.3;

    /** Hybrid search looks deeper in each list than it returns, so a chunk both lists rank fairly well can win. */
    static final int CANDIDATES = 20;

    private final VectorStore vectorStore;
    private final KeywordSearch keywordSearch;
    private final Mode mode;

    public Retriever(VectorStore vectorStore, KeywordSearch keywordSearch, @Value("${documind.retrieval.mode}") Mode mode) {
        this.vectorStore = vectorStore;
        this.keywordSearch = keywordSearch;
        this.mode = mode;
    }

    /** Best chunks from one knowledge base only; the filter is what keeps users' data apart in a shared table. */
    public List<Passage> search(Long knowledgeBaseId, String question) {
        return search(knowledgeBaseId, question, mode);
    }

    List<Passage> search(Long knowledgeBaseId, String question, Mode mode) {
        return switch (mode) {
            case VECTOR -> vectorSearch(knowledgeBaseId, question, TOP_K);
            case KEYWORD -> keywordSearch.search(knowledgeBaseId, question, TOP_K);
            case HYBRID -> RankFusion.fuse(List.of(
                    vectorSearch(knowledgeBaseId, question, CANDIDATES),
                    keywordSearch.search(knowledgeBaseId, question, CANDIDATES)), TOP_K);
        };
    }

    private List<Passage> vectorSearch(Long knowledgeBaseId, String question, int limit) {
        var request = SearchRequest.builder()
                .query(question)
                .topK(limit)
                .similarityThreshold(MIN_SIMILARITY)
                .filterExpression(new FilterExpressionBuilder().eq(DocumentIndexer.KNOWLEDGE_BASE_ID, knowledgeBaseId).build())
                .build();
        return vectorStore.similaritySearch(request).stream().map(Retriever::toPassage).toList();
    }

    private static Passage toPassage(Document chunk) {
        var meta = chunk.getMetadata();
        return new Passage(chunk.getId(), ((Number) meta.get(DocumentIndexer.DOCUMENT_ID)).longValue(),
                (String) meta.get(DocumentIndexer.TITLE), chunk.getText(), chunk.getScore() == null ? 0 : chunk.getScore());
    }
}

package com.mammer.documind.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class Retriever {

    public record Passage(Long documentId, String title, String text, double score) {
    }

    static final int TOP_K = 4;
    static final double MIN_SIMILARITY = 0.3;

    private final VectorStore vectorStore;

    public Retriever(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /** Nearest chunks from one knowledge base only; the filter is what keeps users' data apart in a shared table. */
    public List<Passage> search(Long knowledgeBaseId, String question) {
        var request = SearchRequest.builder()
                .query(question)
                .topK(TOP_K)
                .similarityThreshold(MIN_SIMILARITY)
                .filterExpression(new FilterExpressionBuilder().eq(DocumentIndexer.KNOWLEDGE_BASE_ID, knowledgeBaseId).build())
                .build();
        return vectorStore.similaritySearch(request).stream().map(Retriever::toPassage).toList();
    }

    private static Passage toPassage(Document chunk) {
        var meta = chunk.getMetadata();
        return new Passage(((Number) meta.get(DocumentIndexer.DOCUMENT_ID)).longValue(), (String) meta.get(DocumentIndexer.TITLE),
                chunk.getText(), chunk.getScore() == null ? 0 : chunk.getScore());
    }
}

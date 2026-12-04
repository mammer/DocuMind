package com.mammer.documind.rag;

import com.mammer.documind.knowledge.KnowledgeEvents.DocumentAdded;
import com.mammer.documind.knowledge.KnowledgeEvents.DocumentRemoved;
import com.mammer.documind.knowledge.KnowledgeEvents.KnowledgeBaseRemoved;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

/**
 * Keeps the vector store in step with the documents table.
 * Listeners run after the commit, so a rolled-back insert never reaches the index and the
 * embedding calls (network, slow) do not hold the database transaction open.
 * If embedding fails the document is still saved; {@code POST .../reindex} rebuilds the index.
 */
@Component
public class DocumentIndexer {

    static final String KNOWLEDGE_BASE_ID = "knowledgeBaseId";
    static final String DOCUMENT_ID = "documentId";
    static final String TITLE = "title";

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexer.class);

    private final VectorStore vectorStore;
    private final TokenTextSplitter splitter = TokenTextSplitter.builder().withChunkSize(400).build();

    public DocumentIndexer(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @TransactionalEventListener
    public void on(DocumentAdded event) {
        try {
            index(event.knowledgeBaseId(), event.documentId(), event.title(), event.content());
        } catch (RuntimeException ex) {
            log.warn("Could not index document {}; it is saved and can be reindexed later", event.documentId(), ex);
        }
    }

    @TransactionalEventListener
    public void on(DocumentRemoved event) {
        vectorStore.delete(new FilterExpressionBuilder().eq(DOCUMENT_ID, event.documentId()).build());
    }

    @TransactionalEventListener
    public void on(KnowledgeBaseRemoved event) {
        removeKnowledgeBase(event.knowledgeBaseId());
    }

    public void index(Long knowledgeBaseId, Long documentId, String title, String content) {
        var source = new Document(content, Map.of(KNOWLEDGE_BASE_ID, knowledgeBaseId, DOCUMENT_ID, documentId, TITLE, title));
        List<Document> chunks = splitter.apply(List.of(source));
        vectorStore.add(chunks);
        log.debug("Indexed document {} as {} chunks", documentId, chunks.size());
    }

    public void removeKnowledgeBase(Long knowledgeBaseId) {
        vectorStore.delete(new FilterExpressionBuilder().eq(KNOWLEDGE_BASE_ID, knowledgeBaseId).build());
    }
}

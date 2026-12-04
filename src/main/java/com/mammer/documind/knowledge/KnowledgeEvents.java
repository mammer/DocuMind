package com.mammer.documind.knowledge;

/** Published inside the knowledge transactions; listeners that call slow services wait for the commit. */
public final class KnowledgeEvents {

    private KnowledgeEvents() {
    }

    public record DocumentAdded(Long knowledgeBaseId, Long documentId, String title, String content) {
    }

    public record DocumentRemoved(Long knowledgeBaseId, Long documentId) {
    }

    public record KnowledgeBaseRemoved(Long knowledgeBaseId) {
    }
}

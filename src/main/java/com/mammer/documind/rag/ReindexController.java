package com.mammer.documind.rag;

import com.mammer.documind.auth.CurrentUser;
import com.mammer.documind.knowledge.KnowledgeService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReindexController {

    public record ReindexResult(Long knowledgeBaseId, int documents) {
    }

    private final KnowledgeService knowledge;
    private final DocumentIndexer indexer;

    public ReindexController(KnowledgeService knowledge, DocumentIndexer indexer) {
        this.knowledge = knowledge;
        this.indexer = indexer;
    }

    /** Rebuilds the embeddings of one knowledge base, e.g. after an embedding failure or a model change. */
    @PostMapping("/api/knowledge-bases/{id}/reindex")
    public ReindexResult reindex(@CurrentUser Long userId, @PathVariable Long id) {
        var docs = knowledge.allDocuments(userId, id);
        indexer.removeKnowledgeBase(id);
        docs.forEach(d -> indexer.index(id, d.getId(), d.getTitle(), d.getContent()));
        return new ReindexResult(id, docs.size());
    }
}

package com.mammer.maambot.knowledge;

import com.mammer.maambot.common.NotFoundException;
import com.mammer.maambot.knowledge.KnowledgeDtos.DocumentRequest;
import com.mammer.maambot.knowledge.KnowledgeDtos.DocumentResponse;
import com.mammer.maambot.knowledge.KnowledgeDtos.DocumentSummary;
import com.mammer.maambot.knowledge.KnowledgeDtos.KnowledgeBaseRequest;
import com.mammer.maambot.knowledge.KnowledgeDtos.KnowledgeBaseResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class KnowledgeService {

    private final KnowledgeBaseRepository knowledgeBases;
    private final DocumentRepository documents;

    public KnowledgeService(KnowledgeBaseRepository knowledgeBases, DocumentRepository documents) {
        this.knowledgeBases = knowledgeBases;
        this.documents = documents;
    }

    public Page<KnowledgeBaseResponse> listKnowledgeBases(Long ownerId, Pageable pageable) {
        return knowledgeBases.findByOwnerId(ownerId, pageable).map(KnowledgeBaseResponse::from);
    }

    public KnowledgeBaseResponse getKnowledgeBase(Long ownerId, Long id) {
        return KnowledgeBaseResponse.from(findKnowledgeBase(ownerId, id));
    }

    @Transactional
    public KnowledgeBaseResponse createKnowledgeBase(Long ownerId, KnowledgeBaseRequest request) {
        var saved = knowledgeBases.save(new KnowledgeBase(ownerId, request.name(), request.description()));
        return KnowledgeBaseResponse.from(saved);
    }

    @Transactional
    public KnowledgeBaseResponse updateKnowledgeBase(Long ownerId, Long id, KnowledgeBaseRequest request) {
        var kb = findKnowledgeBase(ownerId, id);
        kb.rename(request.name(), request.description());
        return KnowledgeBaseResponse.from(kb);
    }

    @Transactional
    public void deleteKnowledgeBase(Long ownerId, Long id) {
        knowledgeBases.delete(findKnowledgeBase(ownerId, id));
    }

    public Page<DocumentSummary> listDocuments(Long ownerId, Long knowledgeBaseId, Pageable pageable) {
        findKnowledgeBase(ownerId, knowledgeBaseId);
        return documents.findByKnowledgeBaseId(knowledgeBaseId, pageable).map(DocumentSummary::from);
    }

    public DocumentResponse getDocument(Long ownerId, Long knowledgeBaseId, Long documentId) {
        return DocumentResponse.from(findDocument(ownerId, knowledgeBaseId, documentId));
    }

    @Transactional
    public DocumentResponse addDocument(Long ownerId, Long knowledgeBaseId, DocumentRequest request) {
        var kb = findKnowledgeBase(ownerId, knowledgeBaseId);
        var saved = documents.save(new Document(kb, request.title(), request.content()));
        return DocumentResponse.from(saved);
    }

    @Transactional
    public void deleteDocument(Long ownerId, Long knowledgeBaseId, Long documentId) {
        documents.delete(findDocument(ownerId, knowledgeBaseId, documentId));
    }

    /**
     * Another user's knowledge base is reported as "not found", not "forbidden",
     * so ids cannot be probed to learn what exists.
     */
    KnowledgeBase findKnowledgeBase(Long ownerId, Long id) {
        return knowledgeBases.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new NotFoundException("Knowledge base", id));
    }

    private Document findDocument(Long ownerId, Long knowledgeBaseId, Long documentId) {
        findKnowledgeBase(ownerId, knowledgeBaseId);
        return documents.findByIdAndKnowledgeBaseId(documentId, knowledgeBaseId)
                .orElseThrow(() -> new NotFoundException("Document", documentId));
    }
}

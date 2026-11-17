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

    public Page<KnowledgeBaseResponse> listKnowledgeBases(Pageable pageable) {
        return knowledgeBases.findAll(pageable).map(KnowledgeBaseResponse::from);
    }

    public KnowledgeBaseResponse getKnowledgeBase(Long id) {
        return KnowledgeBaseResponse.from(findKnowledgeBase(id));
    }

    @Transactional
    public KnowledgeBaseResponse createKnowledgeBase(KnowledgeBaseRequest request) {
        var saved = knowledgeBases.save(new KnowledgeBase(request.name(), request.description()));
        return KnowledgeBaseResponse.from(saved);
    }

    @Transactional
    public KnowledgeBaseResponse updateKnowledgeBase(Long id, KnowledgeBaseRequest request) {
        var kb = findKnowledgeBase(id);
        kb.rename(request.name(), request.description());
        return KnowledgeBaseResponse.from(kb);
    }

    @Transactional
    public void deleteKnowledgeBase(Long id) {
        knowledgeBases.delete(findKnowledgeBase(id));
    }

    public Page<DocumentSummary> listDocuments(Long knowledgeBaseId, Pageable pageable) {
        findKnowledgeBase(knowledgeBaseId);
        return documents.findByKnowledgeBaseId(knowledgeBaseId, pageable).map(DocumentSummary::from);
    }

    public DocumentResponse getDocument(Long knowledgeBaseId, Long documentId) {
        return DocumentResponse.from(findDocument(knowledgeBaseId, documentId));
    }

    @Transactional
    public DocumentResponse addDocument(Long knowledgeBaseId, DocumentRequest request) {
        var kb = findKnowledgeBase(knowledgeBaseId);
        var saved = documents.save(new Document(kb, request.title(), request.content()));
        return DocumentResponse.from(saved);
    }

    @Transactional
    public void deleteDocument(Long knowledgeBaseId, Long documentId) {
        documents.delete(findDocument(knowledgeBaseId, documentId));
    }

    private KnowledgeBase findKnowledgeBase(Long id) {
        return knowledgeBases.findById(id).orElseThrow(() -> new NotFoundException("Knowledge base", id));
    }

    private Document findDocument(Long knowledgeBaseId, Long documentId) {
        return documents.findByIdAndKnowledgeBaseId(documentId, knowledgeBaseId)
                .orElseThrow(() -> new NotFoundException("Document", documentId));
    }
}

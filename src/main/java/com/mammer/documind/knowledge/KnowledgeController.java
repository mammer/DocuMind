package com.mammer.documind.knowledge;

import com.mammer.documind.auth.CurrentUser;
import com.mammer.documind.knowledge.KnowledgeDtos.DocumentRequest;
import com.mammer.documind.knowledge.KnowledgeDtos.DocumentResponse;
import com.mammer.documind.knowledge.KnowledgeDtos.DocumentSummary;
import com.mammer.documind.knowledge.KnowledgeDtos.KnowledgeBaseRequest;
import com.mammer.documind.knowledge.KnowledgeDtos.KnowledgeBaseResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeController {

    private final KnowledgeService service;

    public KnowledgeController(KnowledgeService service) {
        this.service = service;
    }

    @GetMapping
    public Page<KnowledgeBaseResponse> list(@CurrentUser Long userId, @PageableDefault(size = 20) Pageable pageable) {
        return service.listKnowledgeBases(userId, pageable);
    }

    @GetMapping("/{id}")
    public KnowledgeBaseResponse get(@CurrentUser Long userId, @PathVariable Long id) {
        return service.getKnowledgeBase(userId, id);
    }

    @PostMapping
    public ResponseEntity<KnowledgeBaseResponse> create(@CurrentUser Long userId, @Valid @RequestBody KnowledgeBaseRequest request) {
        var created = service.createKnowledgeBase(userId, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public KnowledgeBaseResponse update(@CurrentUser Long userId, @PathVariable Long id, @Valid @RequestBody KnowledgeBaseRequest request) {
        return service.updateKnowledgeBase(userId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser Long userId, @PathVariable Long id) {
        service.deleteKnowledgeBase(userId, id);
    }

    @GetMapping("/{id}/documents")
    public Page<DocumentSummary> listDocuments(@CurrentUser Long userId, @PathVariable Long id, @PageableDefault(size = 20) Pageable pageable) {
        return service.listDocuments(userId, id, pageable);
    }

    @GetMapping("/{id}/documents/{documentId}")
    public DocumentResponse getDocument(@CurrentUser Long userId, @PathVariable Long id, @PathVariable Long documentId) {
        return service.getDocument(userId, id, documentId);
    }

    @PostMapping("/{id}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@CurrentUser Long userId, @PathVariable Long id, @Valid @RequestBody DocumentRequest request) {
        return service.addDocument(userId, id, request);
    }

    @DeleteMapping("/{id}/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDocument(@CurrentUser Long userId, @PathVariable Long id, @PathVariable Long documentId) {
        service.deleteDocument(userId, id, documentId);
    }
}

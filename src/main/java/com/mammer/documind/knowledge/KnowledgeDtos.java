package com.mammer.documind.knowledge;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Request and response shapes for the knowledge API. Entities never leave the service layer. */
public final class KnowledgeDtos {

    private KnowledgeDtos() {
    }

    public record KnowledgeBaseRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 500) String description) {
    }

    public record KnowledgeBaseResponse(Long id, String name, String description, Instant createdAt) {
        static KnowledgeBaseResponse from(KnowledgeBase kb) {
            return new KnowledgeBaseResponse(kb.getId(), kb.getName(), kb.getDescription(), kb.getCreatedAt());
        }
    }

    public record DocumentRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 200_000) String content) {
    }

    public record DocumentSummary(Long id, String title, int length, Instant createdAt) {
        static DocumentSummary from(Document d) {
            return new DocumentSummary(d.getId(), d.getTitle(), d.getContent().length(), d.getCreatedAt());
        }
    }

    public record DocumentResponse(Long id, Long knowledgeBaseId, String title, String content, Instant createdAt) {
        static DocumentResponse from(Document d) {
            return new DocumentResponse(d.getId(), d.getKnowledgeBase().getId(), d.getTitle(), d.getContent(), d.getCreatedAt());
        }
    }
}

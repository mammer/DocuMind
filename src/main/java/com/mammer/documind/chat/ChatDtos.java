package com.mammer.documind.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record NewConversation(@NotBlank @Size(max = 200) String title, Long knowledgeBaseId) {
    }

    public record ConversationResponse(Long id, String title, Long knowledgeBaseId, Instant createdAt) {
        static ConversationResponse from(Conversation c) {
            return new ConversationResponse(c.getId(), c.getTitle(), c.getKnowledgeBaseId(), c.getCreatedAt());
        }
    }

    public record Question(@NotBlank @Size(max = 4_000) String content) {
    }

    /** A document that contributed context to an answer. */
    public record Source(Long documentId, String title) {
    }

    /** {@code sources} is filled on the answer returned by "ask"; stored history does not keep it. */
    public record MessageResponse(Long id, ChatMessage.Role role, String content, Instant createdAt, List<Source> sources) {
        static MessageResponse from(ChatMessage m) {
            return from(m, List.of());
        }

        static MessageResponse from(ChatMessage m, List<Source> sources) {
            return new MessageResponse(m.getId(), m.getRole(), m.getContent(), m.getCreatedAt(), sources);
        }
    }
}

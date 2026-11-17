package com.mammer.maambot.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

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

    public record MessageResponse(Long id, ChatMessage.Role role, String content, Instant createdAt) {
        static MessageResponse from(ChatMessage m) {
            return new MessageResponse(m.getId(), m.getRole(), m.getContent(), m.getCreatedAt());
        }
    }
}

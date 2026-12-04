package com.mammer.documind.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByConversationIdOrderByIdAsc(Long conversationId);

    /** Newest first; the service reverses it to build the prompt. */
    List<ChatMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable pageable);
}

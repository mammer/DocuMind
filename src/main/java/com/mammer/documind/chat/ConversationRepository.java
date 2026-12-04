package com.mammer.documind.chat;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Page<Conversation> findByOwnerId(Long ownerId, Pageable pageable);

    Optional<Conversation> findByIdAndOwnerId(Long id, Long ownerId);
}

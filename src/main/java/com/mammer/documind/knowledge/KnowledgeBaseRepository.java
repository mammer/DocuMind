package com.mammer.documind.knowledge;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, Long> {

    Page<KnowledgeBase> findByOwnerId(Long ownerId, Pageable pageable);

    Optional<KnowledgeBase> findByIdAndOwnerId(Long id, Long ownerId);
}

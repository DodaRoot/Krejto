package com.krejto.server.repository;

import com.krejto.server.model.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.awt.print.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findByConversationId (UUID conversationId);
    Optional<Message> findFirstByConversationIdAndSenderIdNotOrderByCreatedAtDesc(UUID conversationId, UUID senderId);
}

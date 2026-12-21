package com.krejto.server.repository;

import com.krejto.server.model.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {
    @Query("SELECT c FROM Conversation c WHERE c.userOne.id = :id OR c.userTwo.id = :id")
    List<Conversation> findByUser(@Param("id") UUID id);
}

package com.krejto.server.model.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "CONVERSATIONS",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_one_id", "user_two_id"}))
public class Conversation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_one_id", nullable = false)
    private User userOne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_two_id", nullable = false)
    private User userTwo;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime userOneLastReadAt;
    private LocalDateTime userTwoLastReadAt;

    public Conversation() {}

    public Conversation(User a, User b) {
        boolean aFirst = a.getId().compareTo(b.getId()) < 0;
        this.userOne = aFirst ? a : b;
        this.userTwo = aFirst ? b : a;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserOneId() {
        return userOne.getId();
    }

    public UUID getUserTwoId() {
        return userTwo.getId();
    }

    public User getUserOne() {
        return userOne;
    }

    public User getUserTwo() {
        return userTwo;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void markReadBy(UUID userId) {
        LocalDateTime now = LocalDateTime.now();
        if (userOne.getId().equals(userId)) userOneLastReadAt = now;
        else if (userTwo.getId().equals(userId)) userTwoLastReadAt = now;
        else throw new IllegalArgumentException("Not a participant");
    }

    public LocalDateTime getLastReadAt(UUID userId) {
        return userOne.getId().equals(userId) ? userOneLastReadAt : userTwoLastReadAt;
    }
}
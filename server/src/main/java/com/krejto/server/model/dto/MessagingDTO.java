package com.krejto.server.model.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.UUID;

public class MessagingDTO {
    public record GetConversationMessagesRequest(@NotNull UUID conversationId) {}

    public record GetConversationResponse(
            UUID conversationId,
            UserDTO.GetUserResponse conversatorDTO,
            LocalDateTime conversatorLastReadAt,
            LocalDateTime createdAt,
            boolean hasUnreadMessages
    ) {}

    public record GetConversationMessageResponse(
            UUID messageId,
            UUID senderId,
            String content,
            LocalDateTime createdAt
    ) {}

    public record CreateConversationRequest(
            @NotNull UUID conversatorId
    ) {}

    public record CreateMessageInConversation(
            @NotNull UUID conversationId,
            @NotNull String content
    ) {}
}

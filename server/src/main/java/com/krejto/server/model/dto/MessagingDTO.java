package com.krejto.server.model.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.UUID;

public class MessagingDTO {
    public record GetConversationMessagesRequest(@NotNull UUID conversationId) {}

    public record GetConversationResponse(
            UUID conversationId,
            UserDTO.GetUserResponse conversatorDTO,
            LocalDateTime conversatorLastReadAt,
            LocalDateTime createdAt
    ) {}

    public record GetConversationMessagesResponse(
            UUID messageId,
            UUID senderId,
            String content,
            LocalDateTime createdAt
    ) {}

    public record CreateConversationRequest(
            @NotNull UUID conversatorId
    ) {}
}

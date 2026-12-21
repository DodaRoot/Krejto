package com.krejto.server.controller;

import com.krejto.server.model.dto.MessagingDTO;
import com.krejto.server.model.entity.Conversation;
import com.krejto.server.service.MessagingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("api/v1/messaging")
public class MessagingController {
    private final MessagingService messagingService;

    public MessagingController(MessagingService messagingService) {
        this.messagingService = messagingService;
    }

    @GetMapping("/getConversations")
    public List<MessagingDTO.GetConversationResponse> getConversations(Principal principal) {
        List<MessagingDTO.GetConversationResponse> getConversationResponses = messagingService.getConversations(principal);
        return getConversationResponses;
    }

    @GetMapping("/getMessagesByConversation")
    public List<MessagingDTO.GetConversationMessageResponse> getMessagesByConversation(Principal principal, @RequestParam UUID conversationId) {
        MessagingDTO.GetConversationMessagesRequest getConversationMessagesRequest = new MessagingDTO.GetConversationMessagesRequest(conversationId);
        List<MessagingDTO.GetConversationMessageResponse> getConversationMessagesResponses = messagingService.getMessagesByConversation(principal, getConversationMessagesRequest);
        return getConversationMessagesResponses;
    }

    @PostMapping("/newConversation")
    public MessagingDTO.GetConversationResponse createConversationWithUser(Principal principal, @Valid @RequestBody MessagingDTO.CreateConversationRequest createConversationRequest) {
        MessagingDTO.GetConversationResponse getConversationResponse = messagingService.createConversationWithUser(principal, createConversationRequest);
        return  getConversationResponse;
    }

    @PostMapping("/newMessageInConversation")
    public MessagingDTO.GetConversationMessageResponse createMessageInConversation(Principal principal, @Valid @RequestBody MessagingDTO.CreateMessageInConversation createMessageInConversation) {
        MessagingDTO.GetConversationMessageResponse getConversationMessageResponse = messagingService.createMessageInConversation(principal, createMessageInConversation);
        return getConversationMessageResponse;
    }
}

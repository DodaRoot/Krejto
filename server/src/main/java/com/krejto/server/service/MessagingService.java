package com.krejto.server.service;

import com.krejto.server.exceptions.UserNotFound;
import com.krejto.server.model.dto.MessagingDTO;
import com.krejto.server.model.dto.UserDTO;
import com.krejto.server.model.entity.Conversation;
import com.krejto.server.model.entity.Message;
import com.krejto.server.model.entity.User;
import com.krejto.server.repository.ConversationRepository;
import com.krejto.server.repository.MessageRepository;
import com.krejto.server.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class MessagingService {
    private final UserRepository userRepository;
    private final MessageRepository messagingRepository;
    private final ConversationRepository conversationRepository;

    public MessagingService(MessageRepository messagingRepository, ConversationRepository conversationRepository,  UserRepository userRepository) {
        this.messagingRepository = messagingRepository;
        this.conversationRepository = conversationRepository;
        this.userRepository = userRepository;
    }

    public List<MessagingDTO.GetConversationResponse> getConversations(Principal principal) {
        User user = userRepository.findByEmail(principal.getName()).orElseThrow(UserNotFound::new);
        List<Conversation> conversations = conversationRepository.findByUser(user.getId());
        List<MessagingDTO.GetConversationResponse> getConversationsResponses = new ArrayList<>();
        for (Conversation conversation : conversations) {
            User conversator;
            if (conversation.getUserOne().getId().equals(user.getId())) {
                conversator = conversation.getUserTwo();
            } else {
                conversator = conversation.getUserOne();
            }
            UserDTO.GetUserResponse getUserResponse = new UserDTO.GetUserResponse(conversator.getId(), conversator.getFullName(), conversator.getEmail(), conversator.getPhoneNumber(), conversator.getCreatedAt());
            Message latestIncomingMessage = messagingRepository.findFirstByConversationIdAndSenderIdNotOrderByCreatedAtDesc(conversation.getId(), user.getId()).orElse(null);
            var userLastReadAt = conversation.getLastReadAt(user.getId());
            boolean hasUnreadMessages = latestIncomingMessage != null
                    && (userLastReadAt == null || latestIncomingMessage.getCreatedAt().isAfter(userLastReadAt));
            MessagingDTO.GetConversationResponse getConversationResponse = new MessagingDTO.GetConversationResponse(conversation.getId(), getUserResponse, conversation.getLastReadAt(conversator.getId()), conversation.getCreatedAt(), hasUnreadMessages);
            getConversationsResponses.add(getConversationResponse);
        }
        return getConversationsResponses;
    }

    public List<MessagingDTO.GetConversationMessageResponse> getMessagesByConversation(Principal principal, MessagingDTO.GetConversationMessagesRequest getConversationMessagesRequest) {
        User user = userRepository.findByEmail(principal.getName()).orElseThrow(UserNotFound::new);
        Conversation conversation = conversationRepository.findById(getConversationMessagesRequest.conversationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!conversation.getUserOneId().equals(user.getId()) && !conversation.getUserTwoId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        conversation.markReadBy(user.getId());
        conversationRepository.save(conversation);

        List<Message> messages = messagingRepository.findByConversationId(getConversationMessagesRequest.conversationId());
        List<MessagingDTO.GetConversationMessageResponse> getConversationMessagesResponses = new ArrayList<>();
        for (Message message : messages) {
            MessagingDTO.GetConversationMessageResponse  getConversationMessagesResponse = new MessagingDTO.GetConversationMessageResponse(message.getId(), message.getSender().getId(), message.getContent(), message.getCreatedAt());
            getConversationMessagesResponses.add(getConversationMessagesResponse);
        }
        return getConversationMessagesResponses;
    }

    public MessagingDTO.GetConversationResponse createConversationWithUser(Principal principal, MessagingDTO.CreateConversationRequest createConversationRequest) {
        User userOne = userRepository.findByEmail(principal.getName()).orElseThrow(UserNotFound::new);
        User conversator = userRepository.findById(createConversationRequest.conversatorId()).orElseThrow(UserNotFound::new);

        Conversation conversation = new Conversation(userOne, conversator);
        conversationRepository.save(conversation);
        UserDTO.GetUserResponse getUserResponse = new UserDTO.GetUserResponse(conversator.getId(), conversator.getFullName(), conversator.getEmail(), conversator.getPhoneNumber(), conversator.getCreatedAt());
        MessagingDTO.GetConversationResponse getConversationResponse = new MessagingDTO.GetConversationResponse(conversation.getId(), getUserResponse, conversation.getLastReadAt(conversator.getId()), conversation.getCreatedAt(), false);

        return getConversationResponse;
    }

    public MessagingDTO.GetConversationMessageResponse createMessageInConversation(Principal principal, MessagingDTO.CreateMessageInConversation createMessageInConversation) {
        Conversation conversation = conversationRepository.findById(createMessageInConversation.conversationId()).orElseThrow();
        User user = userRepository.findByEmail(principal.getName()).orElseThrow(UserNotFound::new);

        if (user != conversation.getUserOne() && user != conversation.getUserTwo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        Message message = new Message(conversation, user, createMessageInConversation.content());
        messagingRepository.save(message);

        MessagingDTO.GetConversationMessageResponse getConversationMessageResponse = new MessagingDTO.GetConversationMessageResponse(message.getId(), message.getSender().getId(), message.getContent(), message.getCreatedAt());

        return getConversationMessageResponse;
    }
}

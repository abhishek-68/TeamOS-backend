package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.ChatMessageResponse;
import com.tos.TeamOS.collaboration.dto.SendChatMessageRequest;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.ChatMessage;
import com.tos.TeamOS.collaboration.model.ChatMessageType;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.collaboration.repository.ChatMessageRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class ChatServiceImpl implements ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public ChatServiceImpl(
            ChatMessageRepository chatMessageRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate,
            ApplicationEventPublisher eventPublisher) {
        this.chatMessageRepository = chatMessageRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getWorkspaceMessages(Long workspaceId, String authenticatedEmail) {
        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        getMembership(workspaceId, currentUser.getId(), "Workspace not found");

        List<ChatMessage> latestDesc = new ArrayList<>(
                chatMessageRepository.findTop100ByWorkspace_IdAndTypeOrderByCreatedAtDesc(
                        workspaceId, ChatMessageType.WORKSPACE_CHAT));
        Collections.reverse(latestDesc);
        return latestDesc.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public ChatMessageResponse sendWorkspaceMessage(
            Long workspaceId,
            SendChatMessageRequest request,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember membership = getMembership(workspaceId, currentUser.getId(), "Workspace not found");

        ChatMessage message = new ChatMessage();
        message.setWorkspace(membership.getWorkspace());
        message.setSender(currentUser);
        message.setType(ChatMessageType.WORKSPACE_CHAT);
        message.setContent(request.content().trim());

        ChatMessage savedMessage = chatMessageRepository.save(message);
        ChatMessageResponse response = toResponse(savedMessage);
        messagingTemplate.convertAndSend("/topic/workspaces/" + workspaceId + "/chat", response);
        eventPublisher.publishEvent(KnowledgeIndexEvent.upsert(
                workspaceId,
                null,
                KnowledgeSourceType.CHAT_MESSAGE,
                savedMessage.getId(),
                "Chat from " + currentUser.getName(),
                currentUser.getName() + " in team chat: " + savedMessage.getContent()
        ));
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getDirectMessages(
            Long workspaceId,
            Long otherUserId,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        getMembership(workspaceId, currentUser.getId(), "Workspace not found");
        getMembership(workspaceId, otherUserId, "Recipient is not a workspace member");

        return chatMessageRepository.findDirectMessagesBetween(workspaceId, currentUser.getId(), otherUserId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public ChatMessageResponse sendDirectMessage(
            Long workspaceId,
            Long recipientUserId,
            SendChatMessageRequest request,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember actorMembership = getMembership(workspaceId, currentUser.getId(), "Workspace not found");

        if (currentUser.getId().equals(recipientUserId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot send a direct message to yourself");
        }

        WorkspaceMember recipientMembership =
                getMembership(workspaceId, recipientUserId, "Recipient is not a workspace member");
        AppUser recipient = recipientMembership.getUser();

        ChatMessage message = new ChatMessage();
        message.setWorkspace(actorMembership.getWorkspace());
        message.setSender(currentUser);
        message.setRecipient(recipient);
        message.setType(ChatMessageType.DIRECT_MESSAGE);
        message.setContent(request.content().trim());

        ChatMessageResponse response = toResponse(chatMessageRepository.save(message));
        messagingTemplate.convertAndSendToUser(recipient.getEmail(), "/queue/direct-messages", response);
        messagingTemplate.convertAndSendToUser(currentUser.getEmail(), "/queue/direct-messages", response);

        eventPublisher.publishEvent(new TeamNotificationEvent(
                recipient.getId(),
                currentUser.getId(),
                workspaceId,
                null,
                null,
                NotificationType.DIRECT_MESSAGE,
                "New message from " + currentUser.getName(),
                truncate(response.content(), 140)
        ));

        return response;
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private WorkspaceMember getMembership(Long workspaceId, Long userId, String notFoundMessage) {
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, notFoundMessage));
    }

    private String truncate(String text, int maxLen) {
        if (text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }

    private ChatMessageResponse toResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getWorkspace().getId(),
                message.getSender().getId(),
                message.getSender().getName(),
                message.getRecipient() != null ? message.getRecipient().getId() : null,
                message.getRecipient() != null ? message.getRecipient().getName() : null,
                message.getType(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}

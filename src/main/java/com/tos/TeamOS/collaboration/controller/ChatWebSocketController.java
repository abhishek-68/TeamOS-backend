package com.tos.TeamOS.collaboration.controller;

import com.tos.TeamOS.collaboration.dto.SendChatMessageRequest;
import com.tos.TeamOS.collaboration.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class ChatWebSocketController {

    private final ChatService chatService;

    public ChatWebSocketController(ChatService chatService) {
        this.chatService = chatService;
    }

    @MessageMapping("/workspaces/{workspaceId}/chat.send")
    public void sendWorkspaceMessage(
            @DestinationVariable Long workspaceId,
            @Valid @Payload SendChatMessageRequest request,
            Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Unauthenticated WebSocket message");
        }
        chatService.sendWorkspaceMessage(workspaceId, request, principal.getName());
    }

    @MessageMapping("/workspaces/{workspaceId}/direct.{recipientUserId}")
    public void sendDirectMessage(
            @DestinationVariable Long workspaceId,
            @DestinationVariable Long recipientUserId,
            @Valid @Payload SendChatMessageRequest request,
            Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Unauthenticated WebSocket message");
        }
        chatService.sendDirectMessage(workspaceId, recipientUserId, request, principal.getName());
    }
}

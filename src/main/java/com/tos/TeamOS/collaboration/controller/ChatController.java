package com.tos.TeamOS.collaboration.controller;

import com.tos.TeamOS.collaboration.dto.ChatMessageResponse;
import com.tos.TeamOS.collaboration.dto.SendChatMessageRequest;
import com.tos.TeamOS.collaboration.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/messages")
    public List<ChatMessageResponse> getWorkspaceMessages(
            @PathVariable Long workspaceId,
            Authentication authentication) {
        return chatService.getWorkspaceMessages(workspaceId, authentication.getName());
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageResponse sendWorkspaceMessage(
            @PathVariable Long workspaceId,
            @Valid @RequestBody SendChatMessageRequest request,
            Authentication authentication) {
        return chatService.sendWorkspaceMessage(workspaceId, request, authentication.getName());
    }

    @GetMapping("/direct/{userId}")
    public List<ChatMessageResponse> getDirectMessages(
            @PathVariable Long workspaceId,
            @PathVariable Long userId,
            Authentication authentication) {
        return chatService.getDirectMessages(workspaceId, userId, authentication.getName());
    }

    @PostMapping("/direct/{userId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageResponse sendDirectMessage(
            @PathVariable Long workspaceId,
            @PathVariable Long userId,
            @Valid @RequestBody SendChatMessageRequest request,
            Authentication authentication) {
        return chatService.sendDirectMessage(workspaceId, userId, request, authentication.getName());
    }
}

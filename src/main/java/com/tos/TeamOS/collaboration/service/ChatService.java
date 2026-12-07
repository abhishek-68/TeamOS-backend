package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.collaboration.dto.ChatMessageResponse;
import com.tos.TeamOS.collaboration.dto.SendChatMessageRequest;

import java.util.List;

public interface ChatService {

    List<ChatMessageResponse> getWorkspaceMessages(Long workspaceId, String authenticatedEmail);

    ChatMessageResponse sendWorkspaceMessage(
            Long workspaceId,
            SendChatMessageRequest request,
            String authenticatedEmail
    );

    List<ChatMessageResponse> getDirectMessages(
            Long workspaceId,
            Long otherUserId,
            String authenticatedEmail
    );

    ChatMessageResponse sendDirectMessage(
            Long workspaceId,
            Long recipientUserId,
            SendChatMessageRequest request,
            String authenticatedEmail
    );
}

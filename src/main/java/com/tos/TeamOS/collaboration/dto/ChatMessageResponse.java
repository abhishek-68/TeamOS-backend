package com.tos.TeamOS.collaboration.dto;

import com.tos.TeamOS.collaboration.model.ChatMessageType;

import java.time.LocalDateTime;

public record ChatMessageResponse(
        Long id,
        Long workspaceId,
        Long senderId,
        String senderName,
        Long recipientId,
        String recipientName,
        ChatMessageType type,
        String content,
        LocalDateTime createdAt
) {}

package com.tos.TeamOS.collaboration.dto;

import com.tos.TeamOS.collaboration.model.NotificationType;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        Long recipientId,
        Long actorId,
        String actorName,
        Long workspaceId,
        Long projectId,
        Long taskId,
        NotificationType type,
        String title,
        String message,
        boolean read,
        LocalDateTime readAt,
        LocalDateTime createdAt
) {}

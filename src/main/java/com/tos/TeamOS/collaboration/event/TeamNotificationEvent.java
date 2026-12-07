package com.tos.TeamOS.collaboration.event;

import com.tos.TeamOS.collaboration.model.NotificationType;

public record TeamNotificationEvent(
        Long recipientId,
        Long actorId,
        Long workspaceId,
        Long projectId,
        Long taskId,
        NotificationType type,
        String title,
        String message
) {}

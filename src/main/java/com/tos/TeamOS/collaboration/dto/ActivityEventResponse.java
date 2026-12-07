package com.tos.TeamOS.collaboration.dto;

import com.tos.TeamOS.collaboration.model.ActivityType;

import java.time.LocalDateTime;

public record ActivityEventResponse(
        Long id,
        Long workspaceId,
        Long projectId,
        Long taskId,
        Long actorId,
        String actorName,
        ActivityType type,
        String summary,
        LocalDateTime createdAt
) {}

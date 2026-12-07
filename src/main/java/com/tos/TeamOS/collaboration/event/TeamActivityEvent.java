package com.tos.TeamOS.collaboration.event;

import com.tos.TeamOS.collaboration.model.ActivityType;

public record TeamActivityEvent(
        Long workspaceId,
        Long projectId,
        Long taskId,
        Long actorId,
        ActivityType type,
        String summary
) {}

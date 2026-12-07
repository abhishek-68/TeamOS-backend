package com.tos.TeamOS.ai.dto;

import java.util.List;

public record TaskBreakdownResponse(
        String provider,
        Long taskId,
        String taskTitle,
        List<String> suggestedSubtasks,
        List<Long> createdSubtaskIds,
        String reasoning
) {}

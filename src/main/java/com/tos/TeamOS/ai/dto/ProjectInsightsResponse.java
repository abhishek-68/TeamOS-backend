package com.tos.TeamOS.ai.dto;

import com.tos.TeamOS.project.model.ProjectStatus;

import java.util.List;

public record ProjectInsightsResponse(
        String provider,
        Long projectId,
        String projectName,
        ProjectStatus status,
        int totalTasks,
        int todoTasks,
        int inProgressTasks,
        int inReviewTasks,
        int doneTasks,
        int overdueTasks,
        int unassignedHighPriorityTasks,
        int completionPercentage,
        String executiveSummary,
        List<String> risks,
        List<AiTaskHighlight> delayedOrAtRiskTasks,
        List<String> recommendedActions
) {}

package com.tos.TeamOS.task.dto;

import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TaskResponse(
        Long id,
        String title,
        String description,
        Long projectId,
        Long workspaceId,
        Long createdBy,
        String createdByName,
        Long assigneeId,
        String assigneeName,
        Long parentTaskId,
        TaskStatus status,
        TaskPriority priority,
        LocalDate dueDate,
        long subtaskCount,
        long commentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}

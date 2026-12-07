package com.tos.TeamOS.project.dto;

import com.tos.TeamOS.project.model.ProjectStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ProjectResponse(
        Long id,
        String name,
        String description,
        Long workspaceId,
        Long createdBy,
        String createdByName,
        ProjectStatus status,
        LocalDate startDate,
        LocalDate dueDate,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
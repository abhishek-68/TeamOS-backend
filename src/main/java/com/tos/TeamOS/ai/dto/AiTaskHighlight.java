package com.tos.TeamOS.ai.dto;

import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;

import java.time.LocalDate;

public record AiTaskHighlight(
        Long id,
        String title,
        TaskStatus status,
        TaskPriority priority,
        LocalDate dueDate,
        String reason
) {}

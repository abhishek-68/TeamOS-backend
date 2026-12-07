package com.tos.TeamOS.ai.dto;

import com.tos.TeamOS.task.model.TaskPriority;

import java.time.LocalDate;
import java.util.List;

public record TaskSuggestionResponse(
        String provider,
        String suggestedTitle,
        String suggestedDescription,
        TaskPriority recommendedPriority,
        LocalDate recommendedDueDate,
        List<String> suggestedSubtasks,
        String reasoning
) {}

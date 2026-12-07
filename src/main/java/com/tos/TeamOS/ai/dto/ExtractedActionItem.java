package com.tos.TeamOS.ai.dto;

import java.time.LocalDate;

public record ExtractedActionItem(
        String title,
        Long suggestedAssigneeId,
        String suggestedAssigneeName,
        LocalDate suggestedDueDate,
        String rationale
) {}

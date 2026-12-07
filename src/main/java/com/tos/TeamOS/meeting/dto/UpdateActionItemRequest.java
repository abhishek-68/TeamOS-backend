package com.tos.TeamOS.meeting.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateActionItemRequest(
        @Size(min = 1, max = 250)
        String title,

        Long assigneeId,

        LocalDate dueDate,

        Boolean completed
) {}

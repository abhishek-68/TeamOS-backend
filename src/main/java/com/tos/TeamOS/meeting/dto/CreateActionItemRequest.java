package com.tos.TeamOS.meeting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateActionItemRequest(
        @NotBlank
        @Size(max = 250)
        String title,

        Long assigneeId,

        LocalDate dueDate
) {}

package com.tos.TeamOS.task.dto;

import com.tos.TeamOS.task.model.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateTaskRequest(
        @NotBlank
        @Size(max = 200)
        String title,

        @Size(max = 2000)
        String description,

        TaskPriority priority,

        LocalDate dueDate,

        Long assigneeId,

        Long parentTaskId
) {}

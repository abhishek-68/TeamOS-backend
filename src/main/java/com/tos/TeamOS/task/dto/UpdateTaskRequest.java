package com.tos.TeamOS.task.dto;

import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateTaskRequest(
        @Size(min = 1, max = 200)
        String title,

        @Size(max = 2000)
        String description,

        TaskStatus status,

        TaskPriority priority,

        LocalDate dueDate
) {}

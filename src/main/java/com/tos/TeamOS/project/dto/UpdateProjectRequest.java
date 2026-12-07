package com.tos.TeamOS.project.dto;

import com.tos.TeamOS.project.model.ProjectStatus;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateProjectRequest(

        @Size(min = 1, max = 150)
        String name,

        @Size(max = 1000)
        String description,

        ProjectStatus status,

        LocalDate startDate,

        LocalDate dueDate

) {}
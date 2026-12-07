package com.tos.TeamOS.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TaskSuggestionRequest(
        @NotBlank
        @Size(max = 1000)
        String prompt
) {}

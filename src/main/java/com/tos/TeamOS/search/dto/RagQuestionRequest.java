package com.tos.TeamOS.search.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RagQuestionRequest(
        @NotBlank
        @Size(max = 1000)
        String question,

        Long projectId,

        @Min(1)
        @Max(15)
        Integer topK
) {}

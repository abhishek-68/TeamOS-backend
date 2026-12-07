package com.tos.TeamOS.search.dto;

import com.tos.TeamOS.search.model.KnowledgeSourceType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SemanticSearchRequest(
        @NotBlank
        @Size(max = 500)
        String query,

        Long projectId,

        List<KnowledgeSourceType> sourceTypes,

        @Min(1)
        @Max(30)
        Integer limit
) {}

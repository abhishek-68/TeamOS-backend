package com.tos.TeamOS.search.dto;

import com.tos.TeamOS.search.model.KnowledgeSourceType;

import java.time.LocalDateTime;

public record SemanticSearchResult(
        KnowledgeSourceType sourceType,
        Long sourceId,
        Long projectId,
        String title,
        String snippet,
        double similarityScore,
        String embeddingModel,
        LocalDateTime updatedAt
) {}

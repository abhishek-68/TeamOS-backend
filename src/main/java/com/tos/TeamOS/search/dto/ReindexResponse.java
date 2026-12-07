package com.tos.TeamOS.search.dto;

public record ReindexResponse(
        Long workspaceId,
        int indexedCount,
        String embeddingModel
) {}

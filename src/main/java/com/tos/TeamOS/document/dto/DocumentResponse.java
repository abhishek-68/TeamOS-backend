package com.tos.TeamOS.document.dto;

import java.time.LocalDateTime;

public record DocumentResponse(
        Long id,
        Long workspaceId,
        Long projectId,
        String projectName,
        Long createdBy,
        String createdByName,
        Long lastEditedBy,
        String lastEditedByName,
        String title,
        String content,
        String tags,
        String attachmentName,
        String attachmentUrl,
        int currentVersion,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}

package com.tos.TeamOS.document.dto;

import java.time.LocalDateTime;

public record DocumentVersionResponse(
        Long id,
        Long documentId,
        int versionNumber,
        String title,
        String content,
        String changeSummary,
        Long editedBy,
        String editedByName,
        LocalDateTime createdAt
) {}

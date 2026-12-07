package com.tos.TeamOS.document.dto;

import jakarta.validation.constraints.Size;

public record UpdateDocumentRequest(
        @Size(min = 1, max = 200)
        String title,

        @Size(min = 1, max = 50000)
        String content,

        @Size(max = 300)
        String tags,

        @Size(max = 255)
        String attachmentName,

        @Size(max = 1000)
        String attachmentUrl,

        @Size(max = 300)
        String changeSummary,

        Long projectId
) {}

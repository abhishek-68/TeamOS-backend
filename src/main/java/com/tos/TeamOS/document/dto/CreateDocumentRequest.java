package com.tos.TeamOS.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDocumentRequest(
        @NotBlank
        @Size(max = 200)
        String title,

        @NotBlank
        @Size(max = 50000)
        String content,

        @Size(max = 300)
        String tags,

        @Size(max = 255)
        String attachmentName,

        @Size(max = 1000)
        String attachmentUrl,

        Long projectId
) {}

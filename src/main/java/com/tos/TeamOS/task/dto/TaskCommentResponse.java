package com.tos.TeamOS.task.dto;

import java.time.LocalDateTime;

public record TaskCommentResponse(
        Long id,
        Long taskId,
        Long authorId,
        String authorName,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}

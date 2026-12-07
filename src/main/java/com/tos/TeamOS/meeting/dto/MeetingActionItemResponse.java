package com.tos.TeamOS.meeting.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record MeetingActionItemResponse(
        Long id,
        Long meetingId,
        String title,
        Long assigneeId,
        String assigneeName,
        LocalDate dueDate,
        boolean completed,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}

package com.tos.TeamOS.meeting.dto;

import com.tos.TeamOS.meeting.model.MeetingStatus;

import java.time.LocalDateTime;
import java.util.List;

public record MeetingResponse(
        Long id,
        Long workspaceId,
        Long projectId,
        String projectName,
        Long organizerId,
        String organizerName,
        String title,
        String description,
        String agenda,
        String notes,
        String outcomes,
        LocalDateTime scheduledAt,
        Integer durationMinutes,
        String locationOrLink,
        MeetingStatus status,
        List<MeetingAttendeeResponse> attendees,
        List<MeetingActionItemResponse> actionItems,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}

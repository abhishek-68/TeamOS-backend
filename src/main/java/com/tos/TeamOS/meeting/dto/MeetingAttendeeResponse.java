package com.tos.TeamOS.meeting.dto;

import com.tos.TeamOS.meeting.model.AttendeeStatus;

import java.time.LocalDateTime;

public record MeetingAttendeeResponse(
        Long userId,
        String name,
        String email,
        AttendeeStatus status,
        LocalDateTime addedAt
) {}

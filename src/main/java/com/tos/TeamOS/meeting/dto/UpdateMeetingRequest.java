package com.tos.TeamOS.meeting.dto;

import com.tos.TeamOS.meeting.model.MeetingStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record UpdateMeetingRequest(
        @Size(min = 1, max = 200)
        String title,

        @Size(max = 1000)
        String description,

        @Size(max = 10000)
        String agenda,

        @Size(max = 20000)
        String notes,

        @Size(max = 10000)
        String outcomes,

        LocalDateTime scheduledAt,

        @Min(5)
        @Max(480)
        Integer durationMinutes,

        @Size(max = 500)
        String locationOrLink,

        MeetingStatus status,

        Long projectId
) {}

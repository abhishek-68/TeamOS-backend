package com.tos.TeamOS.meeting.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public record CreateMeetingRequest(
        @NotBlank
        @Size(max = 200)
        String title,

        @Size(max = 1000)
        String description,

        @Size(max = 10000)
        String agenda,

        @NotNull
        LocalDateTime scheduledAt,

        @Min(5)
        @Max(480)
        Integer durationMinutes,

        @Size(max = 500)
        String locationOrLink,

        Long projectId,

        List<Long> attendeeIds
) {}

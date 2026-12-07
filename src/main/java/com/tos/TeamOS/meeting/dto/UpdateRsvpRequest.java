package com.tos.TeamOS.meeting.dto;

import com.tos.TeamOS.meeting.model.AttendeeStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateRsvpRequest(
        @NotNull AttendeeStatus status
) {}

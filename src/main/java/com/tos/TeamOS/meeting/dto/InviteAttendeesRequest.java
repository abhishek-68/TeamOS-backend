package com.tos.TeamOS.meeting.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record InviteAttendeesRequest(
        @NotEmpty List<Long> userIds
) {}

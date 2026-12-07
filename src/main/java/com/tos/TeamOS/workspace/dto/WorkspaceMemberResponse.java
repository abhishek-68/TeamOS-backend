package com.tos.TeamOS.workspace.dto;

import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import java.time.LocalDateTime;

public record WorkspaceMemberResponse(
        Long userId,
        String name,
        String email,
        WorkspaceRole role,
        LocalDateTime joinedAt
) {}
package com.tos.TeamOS.workspace.dto;

import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(
        @NotNull WorkspaceRole role
) {}
package com.tos.TeamOS.workspace.dto;

import jakarta.validation.constraints.Size;

public record UpdateWorkspaceRequest(@Size(min = 1, max = 100) String name, @Size(max = 500) String description) {

}
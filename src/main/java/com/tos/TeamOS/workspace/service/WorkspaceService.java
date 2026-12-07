package com.tos.TeamOS.workspace.service;

import com.tos.TeamOS.workspace.dto.*;

import java.util.List;

public interface WorkspaceService {
    WorkspaceResponse createWorkspace(
            CreateWorkspaceRequest request,
            String authenticatedEmail
    );

    List<WorkspaceResponse> getMyWorkspaces(
            String authenticatedEmail
    );

    WorkspaceResponse getWorkspaceById(
            Long workspaceId,
            String authenticatedEmail
    );

    WorkspaceResponse updateWorkspace(Long workspaceId, UpdateWorkspaceRequest request, String authenticatedEmail);

    List<WorkspaceMemberResponse> getMembers(
            Long workspaceId,
            String authenticatedEmail
    );

    WorkspaceMemberResponse addMember(
            Long workspaceId,
            AddWorkspaceMemberRequest request,
            String authenticatedEmail
    );

    WorkspaceMemberResponse updateMemberRole(
            Long workspaceId,
            Long userId,
            UpdateMemberRoleRequest request,
            String authenticatedEmail
    );

    void removeMember(
            Long workspaceId,
            Long userId,
            String authenticatedEmail
    );

    WorkspaceResponse transferOwnership(
            Long workspaceId,
            TransferOwnershipRequest request,
            String authenticatedEmail
    );

    void deleteWorkspace(
            Long workspaceId,
            String authenticatedEmail
    );
}

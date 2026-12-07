package com.tos.TeamOS.workspace.controller;

import com.tos.TeamOS.workspace.dto.*;
import com.tos.TeamOS.workspace.service.WorkspaceService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceResponse createWorkspace(
            @Valid @RequestBody CreateWorkspaceRequest request,
            Authentication authentication) {

        return workspaceService.createWorkspace(
                request,
                authentication.getName()
        );
    }

    @GetMapping
    public List<WorkspaceResponse> getMyWorkspaces(
            Authentication authentication) {

        return workspaceService.getMyWorkspaces(
                authentication.getName()
        );
    }

    @GetMapping("/{workspaceId}")
    public WorkspaceResponse getWorkspaceById(
            @PathVariable Long workspaceId,
            Authentication authentication) {

        return workspaceService.getWorkspaceById(
                workspaceId,
                authentication.getName()
        );
    }

    @PatchMapping("/{workspaceId}")
    public WorkspaceResponse updateWorkspace(
            @PathVariable Long workspaceId,
            @Valid @RequestBody UpdateWorkspaceRequest request,
            Authentication authentication) {

        return workspaceService.updateWorkspace(
                workspaceId,
                request,
                authentication.getName()
        );
    }

    @GetMapping("/{workspaceId}/members")
    public List<WorkspaceMemberResponse> getMembers(
            @PathVariable Long workspaceId,
            Authentication authentication) {

        return workspaceService.getMembers(
                workspaceId, authentication.getName()
        );
    }

    @PostMapping("/{workspaceId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceMemberResponse addMember(
            @PathVariable Long workspaceId,
            @Valid @RequestBody AddWorkspaceMemberRequest request,
            Authentication authentication) {

        return workspaceService.addMember(
                workspaceId, request, authentication.getName()
        );
    }

    @PatchMapping("/{workspaceId}/members/{userId}")
    public WorkspaceMemberResponse updateMemberRole(
            @PathVariable Long workspaceId,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateMemberRoleRequest request,
            Authentication authentication) {

        return workspaceService.updateMemberRole(
                workspaceId, userId, request, authentication.getName()
        );
    }

    @DeleteMapping("/{workspaceId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(
            @PathVariable Long workspaceId,
            @PathVariable Long userId,
            Authentication authentication) {

        workspaceService.removeMember(
                workspaceId, userId, authentication.getName()
        );
    }

    @PatchMapping("/{workspaceId}/owner")
    public WorkspaceResponse transferOwnership(
            @PathVariable Long workspaceId,
            @Valid @RequestBody TransferOwnershipRequest request,
            Authentication authentication) {

        return workspaceService.transferOwnership(
                workspaceId, request, authentication.getName()
        );
    }

    @DeleteMapping("/{workspaceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorkspace(
            @PathVariable Long workspaceId,
            Authentication authentication) {

        workspaceService.deleteWorkspace(
                workspaceId, authentication.getName()
        );
    }
}
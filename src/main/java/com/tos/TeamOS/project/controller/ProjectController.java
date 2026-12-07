package com.tos.TeamOS.project.controller;

import com.tos.TeamOS.project.dto.CreateProjectRequest;
import com.tos.TeamOS.project.dto.UpdateProjectRequest;
import com.tos.TeamOS.project.dto.ProjectResponse;

import com.tos.TeamOS.project.service.ProjectService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    // Create project
    @PostMapping("/workspaces/{workspaceId}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(
            @PathVariable Long workspaceId,
            @Valid @RequestBody CreateProjectRequest request,
            Authentication authentication) {

        return projectService.createProject(
                workspaceId,
                request,
                authentication.getName()
        );
    }

    // Get all workspace projects
    @GetMapping("/workspaces/{workspaceId}/projects")
    public List<ProjectResponse> getWorkspaceProjects(
            @PathVariable Long workspaceId,
            Authentication authentication) {

        return projectService.getWorkspaceProjects(
                workspaceId,
                authentication.getName()
        );
    }

    // Get project details
    @GetMapping("/projects/{projectId}")
    public ProjectResponse getProjectById(
            @PathVariable Long projectId,
            Authentication authentication) {

        return projectService.getProjectById(
                projectId,
                authentication.getName()
        );
    }

    // Update project
    @PatchMapping("/projects/{projectId}")
    public ProjectResponse updateProject(
            @PathVariable Long projectId,
            @Valid @RequestBody UpdateProjectRequest request,
            Authentication authentication) {

        return projectService.updateProject(
                projectId,
                request,
                authentication.getName()
        );
    }

    // Delete project
    @DeleteMapping("/projects/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProject(
            @PathVariable Long projectId,
            Authentication authentication) {

        projectService.deleteProject(
                projectId,
                authentication.getName()
        );
    }
}
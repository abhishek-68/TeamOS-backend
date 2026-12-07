package com.tos.TeamOS.project.service;

import com.tos.TeamOS.project.dto.CreateProjectRequest;
import com.tos.TeamOS.project.dto.UpdateProjectRequest;
import com.tos.TeamOS.project.dto.ProjectResponse;

import java.util.List;

public interface ProjectService {

    ProjectResponse createProject(
            Long workspaceId,
            CreateProjectRequest request,
            String authenticatedEmail
    );

    List<ProjectResponse> getWorkspaceProjects(
            Long workspaceId,
            String authenticatedEmail
    );

    ProjectResponse getProjectById(
            Long projectId,
            String authenticatedEmail
    );

    ProjectResponse updateProject(
            Long projectId,
            UpdateProjectRequest request,
            String authenticatedEmail
    );

    void deleteProject(
            Long projectId,
            String authenticatedEmail
    );
}
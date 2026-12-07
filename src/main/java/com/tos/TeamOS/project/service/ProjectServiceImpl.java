package com.tos.TeamOS.project.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;

import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

import com.tos.TeamOS.project.dto.CreateProjectRequest;
import com.tos.TeamOS.project.dto.UpdateProjectRequest;
import com.tos.TeamOS.project.dto.ProjectResponse;

import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.model.ProjectStatus;

import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ProjectServiceImpl implements ProjectService {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TaskCommentRepository taskCommentRepository;
    private final MeetingRepository meetingRepository;
    private final DocumentRepository documentRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ProjectServiceImpl(
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            TaskCommentRepository taskCommentRepository,
            MeetingRepository meetingRepository,
            DocumentRepository documentRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {

        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.taskCommentRepository = taskCommentRepository;
        this.meetingRepository = meetingRepository;
        this.documentRepository = documentRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    // Get authenticated user
    private AppUser getAuthenticatedUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"
                ));
    }

    // Get workspace membership
    private WorkspaceMember getMembership(
            Long workspaceId,
            Long userId) {

        return memberRepository
                .findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Workspace not found"
                ));
    }

    // Check OWNER or ADMIN permissions
    private void requireAdminOrOwner(WorkspaceMember member) {

        if (member.getRole() != WorkspaceRole.OWNER
                && member.getRole() != WorkspaceRole.ADMIN) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Owner or admin permission required"
            );
        }
    }

    // Get project and verify membership
    private Project getAuthorizedProject(
            Long projectId,
            Long userId) {

        Project project = findProjectOrThrow(projectId);

        getMembership(
                project.getWorkspace().getId(),
                userId
        );

        return project;
    }

    private Project findProjectOrThrow(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"
                ));
    }

    // Convert entity to DTO
    private ProjectResponse toResponse(Project project) {

        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getWorkspace().getId(),
                project.getCreatedBy().getId(),
                project.getCreatedBy().getName(),
                project.getStatus(),
                project.getStartDate(),
                project.getDueDate(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    // 1. Create project
    @Override
    @Transactional
    public ProjectResponse createProject(
            Long workspaceId,
            CreateProjectRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        WorkspaceMember membership =
                getMembership(workspaceId, user.getId());

        requireAdminOrOwner(membership);

        validateDates(request.startDate(), request.dueDate());

        Workspace workspace = membership.getWorkspace();

        Project project = new Project();

        project.setName(request.name().trim());
        project.setDescription(request.description());
        project.setWorkspace(workspace);
        project.setCreatedBy(user);
        project.setStatus(ProjectStatus.PLANNING);
        project.setStartDate(request.startDate());
        project.setDueDate(request.dueDate());

        Project savedProject = projectRepository.save(project);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                savedProject.getId(),
                null,
                user.getId(),
                ActivityType.PROJECT_CREATED,
                user.getName() + " created project \"" + savedProject.getName() + "\""
        ));
        eventPublisher.publishEvent(buildProjectVectorEvent(savedProject));

        return toResponse(savedProject);
    }

    // 2. Get all projects in workspace
    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> getWorkspaceProjects(
            Long workspaceId,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        getMembership(workspaceId, user.getId());

        return projectRepository.findByWorkspace_Id(workspaceId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // 3. Get project details
    @Override
    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(
            Long projectId,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        Project project = getAuthorizedProject(
                projectId,
                user.getId()
        );

        return toResponse(project);
    }

    // 4. Update project
    @Override
    @Transactional
    public ProjectResponse updateProject(
            Long projectId,
            UpdateProjectRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        Project project = findProjectOrThrow(projectId);

        WorkspaceMember membership = getMembership(
                project.getWorkspace().getId(),
                user.getId()
        );

        requireAdminOrOwner(membership);

        if (request.name() == null
                && request.description() == null
                && request.status() == null
                && request.startDate() == null
                && request.dueDate() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Provide at least one field to update"
            );
        }

        if (request.name() != null) {

            if (request.name().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Project name cannot be blank"
                );
            }

            project.setName(request.name().trim());
        }

        if (request.description() != null) {
            project.setDescription(request.description());
        }

        if (request.status() != null) {
            project.setStatus(request.status());
        }

        if (request.startDate() != null) {
            project.setStartDate(request.startDate());
        }

        if (request.dueDate() != null) {
            project.setDueDate(request.dueDate());
        }

        validateDates(
                project.getStartDate(),
                project.getDueDate()
        );

        eventPublisher.publishEvent(new TeamActivityEvent(
                project.getWorkspace().getId(),
                project.getId(),
                null,
                user.getId(),
                ActivityType.PROJECT_UPDATED,
                user.getName() + " updated project \"" + project.getName() + "\""
        ));
        eventPublisher.publishEvent(buildProjectVectorEvent(project));

        return toResponse(project);
    }

    // 5. Delete project
    @Override
    @Transactional
    public void deleteProject(
            Long projectId,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        Project project = findProjectOrThrow(projectId);

        WorkspaceMember membership = getMembership(
                project.getWorkspace().getId(),
                user.getId()
        );

        requireAdminOrOwner(membership);

        Long workspaceId = project.getWorkspace().getId();
        String projectName = project.getName();

        meetingRepository.clearProjectByProjectId(projectId);
        documentRepository.clearProjectByProjectId(projectId);
        taskCommentRepository.deleteByProjectId(projectId);
        taskRepository.clearParentTaskByProjectId(projectId);
        taskRepository.deleteByProjectId(projectId);
        projectRepository.delete(project);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                projectId,
                null,
                user.getId(),
                ActivityType.PROJECT_DELETED,
                user.getName() + " deleted project \"" + projectName + "\""
        ));
        eventPublisher.publishEvent(KnowledgeIndexEvent.removeProject(projectId));
    }

    private KnowledgeIndexEvent buildProjectVectorEvent(Project project) {
        String description = project.getDescription() != null ? project.getDescription() : "";
        String content = "Project " + project.getName() + " [" + project.getStatus() + "] " + description;
        return KnowledgeIndexEvent.upsert(
                project.getWorkspace().getId(),
                project.getId(),
                KnowledgeSourceType.PROJECT,
                project.getId(),
                project.getName(),
                content
        );
    }

    // Validate project dates
    private void validateDates(
            java.time.LocalDate startDate,
            java.time.LocalDate dueDate) {

        if (startDate != null
                && dueDate != null
                && dueDate.isBefore(startDate)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Due date cannot be before start date"
            );
        }
    }
}
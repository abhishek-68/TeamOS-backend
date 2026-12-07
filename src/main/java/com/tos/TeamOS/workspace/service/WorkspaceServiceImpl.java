package com.tos.TeamOS.workspace.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.collaboration.repository.ActivityEventRepository;
import com.tos.TeamOS.collaboration.repository.ChatMessageRepository;
import com.tos.TeamOS.collaboration.repository.NotificationRepository;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.document.repository.DocumentVersionRepository;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.dto.*;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import com.tos.TeamOS.workspace.repository.WorkspaceRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class WorkspaceServiceImpl implements WorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final TaskCommentRepository taskCommentRepository;
    private final ActivityEventRepository activityEventRepository;
    private final NotificationRepository notificationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final MeetingActionItemRepository meetingActionItemRepository;
    private final MeetingAttendeeRepository meetingAttendeeRepository;
    private final MeetingRepository meetingRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public WorkspaceServiceImpl(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            TaskCommentRepository taskCommentRepository,
            ActivityEventRepository activityEventRepository,
            NotificationRepository notificationRepository,
            ChatMessageRepository chatMessageRepository,
            MeetingActionItemRepository meetingActionItemRepository,
            MeetingAttendeeRepository meetingAttendeeRepository,
            MeetingRepository meetingRepository,
            DocumentVersionRepository documentVersionRepository,
            DocumentRepository documentRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.taskCommentRepository = taskCommentRepository;
        this.activityEventRepository = activityEventRepository;
        this.notificationRepository = notificationRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.meetingActionItemRepository = meetingActionItemRepository;
        this.meetingAttendeeRepository = meetingAttendeeRepository;
        this.meetingRepository = meetingRepository;
        this.documentVersionRepository = documentVersionRepository;
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public WorkspaceResponse createWorkspace(
            CreateWorkspaceRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        Workspace workspace = new Workspace();
        workspace.setName(request.name().trim());
        workspace.setDescription(request.description());
        workspace.setOwner(user);

        Workspace saved = workspaceRepository.save(workspace);

        WorkspaceMember membership = new WorkspaceMember();
        membership.setWorkspace(saved);
        membership.setUser(user);
        membership.setRole(WorkspaceRole.OWNER);

        memberRepository.save(membership);

        eventPublisher.publishEvent(new TeamActivityEvent(
                saved.getId(),
                null,
                null,
                user.getId(),
                ActivityType.WORKSPACE_CREATED,
                user.getName() + " created workspace \"" + saved.getName() + "\""
        ));

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceResponse> getMyWorkspaces(
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);

        return memberRepository.findByUser_Id(user.getId())
                .stream()
                .map(WorkspaceMember::getWorkspace)
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WorkspaceResponse getWorkspaceById(
            Long workspaceId,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember membership = getMembership(workspaceId, user.getId());

        return toResponse(membership.getWorkspace());
    }

    @Override
    @Transactional
    public WorkspaceResponse updateWorkspace(Long workspaceId, UpdateWorkspaceRequest request, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireAdminOrOwner(membership);

        if (request.name() == null
                && request.description() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Provide at least one field to update"
            );
        }

        Workspace workspace = membership.getWorkspace();

        if (request.name() != null) {
            if (request.name().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Workspace name cannot be blank"
                );
            }

            workspace.setName(request.name().trim());
        }

        if (request.description() != null) {
            workspace.setDescription(request.description());
        }

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspace.getId(),
                null,
                null,
                user.getId(),
                ActivityType.WORKSPACE_UPDATED,
                user.getName() + " updated workspace \"" + workspace.getName() + "\""
        ));

        return toResponse(workspace);
    }


    private WorkspaceResponse toResponse(Workspace workspace) {
        return new WorkspaceResponse(
                workspace.getId(),
                workspace.getName(),
                workspace.getDescription(),
                workspace.getOwner().getId(),
                workspace.getCreatedAt(),
                workspace.getUpdatedAt()
        );
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"
                ));
    }

    private WorkspaceMember getMembership(
            Long workspaceId, Long userId) {
        return memberRepository
                .findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Workspace not found"
                ));
    }

    private void requireAdminOrOwner(WorkspaceMember member) {
        if (member.getRole() != WorkspaceRole.OWNER
                && member.getRole() != WorkspaceRole.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Owner or admin permission required"
            );
        }
    }

    private void requireOwner(WorkspaceMember member, String message) {
        if (member.getRole() != WorkspaceRole.OWNER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    message
            );
        }
    }

    private WorkspaceMemberResponse toMemberResponse(
            WorkspaceMember member) {
        return new WorkspaceMemberResponse(
                member.getUser().getId(),
                member.getUser().getName(),
                member.getUser().getEmail(),
                member.getRole(),
                member.getJoinedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceMemberResponse> getMembers(
            Long workspaceId, String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);

        getMembership(workspaceId, currentUser.getId());

        return memberRepository.findByWorkspace_Id(workspaceId)
                .stream()
                .map(this::toMemberResponse)
                .toList();
    }

    @Override
    @Transactional
    public WorkspaceMemberResponse addMember(
            Long workspaceId,
            AddWorkspaceMemberRequest request,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);

        WorkspaceMember actor =
                getMembership(workspaceId, currentUser.getId());

        requireAdminOrOwner(actor);

        String email = request.email().trim().toLowerCase(Locale.ROOT);

        AppUser newUser = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Registered user not found"
                ));

        if (memberRepository.existsByWorkspace_IdAndUser_Id(
                workspaceId, newUser.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "User is already a workspace member"
            );
        }

        Workspace workspace = actor.getWorkspace();

        WorkspaceMember membership = new WorkspaceMember();
        membership.setWorkspace(workspace);
        membership.setUser(newUser);
        membership.setRole(WorkspaceRole.MEMBER);

        WorkspaceMember savedMembership = memberRepository.save(membership);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                null,
                null,
                currentUser.getId(),
                ActivityType.MEMBER_ADDED,
                currentUser.getName() + " added " + newUser.getName() + " to the workspace"
        ));
        eventPublisher.publishEvent(new TeamNotificationEvent(
                newUser.getId(),
                currentUser.getId(),
                workspaceId,
                null,
                null,
                NotificationType.WORKSPACE_ADDED,
                "Added to workspace " + workspace.getName(),
                currentUser.getName() + " added you as a MEMBER."
        ));

        return toMemberResponse(savedMembership);
    }

    @Override
    @Transactional
    public WorkspaceMemberResponse updateMemberRole(
            Long workspaceId,
            Long userId,
            UpdateMemberRoleRequest request,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);

        WorkspaceMember actor =
                getMembership(workspaceId, currentUser.getId());

        requireAdminOrOwner(actor);

        WorkspaceMember target = getMembership(workspaceId, userId);

        if (target.getRole() == WorkspaceRole.OWNER) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The owner role cannot be changed here"
            );
        }

        if (request.role() == WorkspaceRole.OWNER) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Ownership transfer requires a separate operation"
            );
        }

        if (actor.getRole() == WorkspaceRole.ADMIN
                && (target.getRole() == WorkspaceRole.ADMIN
                || request.role() == WorkspaceRole.ADMIN)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the owner can manage admin roles"
            );
        }

        target.setRole(request.role());

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                null,
                null,
                currentUser.getId(),
                ActivityType.MEMBER_ROLE_UPDATED,
                currentUser.getName() + " changed " + target.getUser().getName() + "'s role to " + request.role()
        ));
        eventPublisher.publishEvent(new TeamNotificationEvent(
                target.getUser().getId(),
                currentUser.getId(),
                workspaceId,
                null,
                null,
                NotificationType.ROLE_UPDATED,
                "Workspace role updated",
                currentUser.getName() + " updated your role to " + request.role() + "."
        ));

        return toMemberResponse(target);
    }

    @Override
    @Transactional
    public void removeMember(
            Long workspaceId,
            Long userId,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);

        WorkspaceMember actor =
                getMembership(workspaceId, currentUser.getId());

        WorkspaceMember target = getMembership(workspaceId, userId);

        boolean isSelfRemoval = currentUser.getId().equals(userId);

        if (target.getRole() == WorkspaceRole.OWNER) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Transfer ownership before removing the owner"
            );
        }

        if (!isSelfRemoval) {
            requireAdminOrOwner(actor);

            if (actor.getRole() == WorkspaceRole.ADMIN
                    && target.getRole() == WorkspaceRole.ADMIN) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Admins cannot remove other admins"
                );
            }
        }

        String targetName = target.getUser().getName();
        memberRepository.delete(target);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                null,
                null,
                currentUser.getId(),
                ActivityType.MEMBER_REMOVED,
                isSelfRemoval
                        ? currentUser.getName() + " left the workspace"
                        : currentUser.getName() + " removed " + targetName + " from the workspace"
        ));
    }

    @Override
    @Transactional
    public WorkspaceResponse transferOwnership(
            Long workspaceId,
            TransferOwnershipRequest request,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember actor = getMembership(workspaceId, currentUser.getId());
        requireOwner(actor, "Only the workspace owner can transfer ownership");

        if (currentUser.getId().equals(request.newOwnerUserId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "You are already the workspace owner"
            );
        }

        WorkspaceMember target = memberRepository
                .findByWorkspace_IdAndUser_Id(workspaceId, request.newOwnerUserId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Target user is not a workspace member"
                ));

        Workspace workspace = actor.getWorkspace();
        workspace.setOwner(target.getUser());
        actor.setRole(WorkspaceRole.ADMIN);
        target.setRole(WorkspaceRole.OWNER);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                null,
                null,
                currentUser.getId(),
                ActivityType.OWNERSHIP_TRANSFERRED,
                currentUser.getName() + " transferred workspace ownership to " + target.getUser().getName()
        ));
        eventPublisher.publishEvent(new TeamNotificationEvent(
                target.getUser().getId(),
                currentUser.getId(),
                workspaceId,
                null,
                null,
                NotificationType.OWNERSHIP_TRANSFERRED,
                "You are now owner of " + workspace.getName(),
                currentUser.getName() + " transferred workspace ownership to you."
        ));

        return toResponse(workspace);
    }

    @Override
    @Transactional
    public void deleteWorkspace(
            Long workspaceId,
            String authenticatedEmail) {

        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember actor = getMembership(workspaceId, currentUser.getId());
        requireOwner(actor, "Only the workspace owner can delete the workspace");

        meetingActionItemRepository.deleteByWorkspaceId(workspaceId);
        meetingAttendeeRepository.deleteByWorkspaceId(workspaceId);
        meetingRepository.deleteByWorkspaceId(workspaceId);
        documentVersionRepository.deleteByWorkspaceId(workspaceId);
        documentRepository.deleteByWorkspaceId(workspaceId);
        chatMessageRepository.deleteByWorkspaceId(workspaceId);
        activityEventRepository.deleteByWorkspaceId(workspaceId);
        notificationRepository.deleteByWorkspaceId(workspaceId);
        taskCommentRepository.deleteByWorkspaceId(workspaceId);
        taskRepository.clearParentTaskByWorkspaceId(workspaceId);
        taskRepository.deleteByWorkspaceId(workspaceId);
        projectRepository.deleteByWorkspace_Id(workspaceId);
        memberRepository.deleteByWorkspace_Id(workspaceId);
        workspaceRepository.delete(actor.getWorkspace());
        eventPublisher.publishEvent(KnowledgeIndexEvent.removeWorkspace(workspaceId));
    }
}
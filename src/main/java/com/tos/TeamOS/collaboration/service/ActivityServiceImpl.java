package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.ActivityEventResponse;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.model.ActivityEvent;
import com.tos.TeamOS.collaboration.repository.ActivityEventRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import com.tos.TeamOS.workspace.repository.WorkspaceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ActivityServiceImpl implements ActivityService {

    private final ActivityEventRepository activityRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public ActivityServiceImpl(
            ActivityEventRepository activityRepository,
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate) {
        this.activityRepository = activityRepository;
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ActivityEventResponse recordActivity(TeamActivityEvent event) {
        Workspace workspace = workspaceRepository.findById(event.workspaceId()).orElse(null);
        AppUser actor = event.actorId() != null ? userRepository.findById(event.actorId()).orElse(null) : null;
        if (workspace == null || actor == null) {
            return null;
        }

        ActivityEvent entity = new ActivityEvent();
        entity.setWorkspace(workspace);
        entity.setProjectId(event.projectId());
        entity.setTaskId(event.taskId());
        entity.setActor(actor);
        entity.setType(event.type());
        entity.setSummary(event.summary());

        ActivityEventResponse response = toResponse(activityRepository.save(entity));
        messagingTemplate.convertAndSend("/topic/workspaces/" + workspace.getId() + "/activity", response);
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityEventResponse> getWorkspaceActivity(Long workspaceId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        requireMembership(workspaceId, user.getId());

        return activityRepository.findTop50ByWorkspace_IdOrderByCreatedAtDesc(workspaceId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityEventResponse> getProjectActivity(Long projectId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        requireMembership(project.getWorkspace().getId(), user.getId());

        return activityRepository.findTop50ByProjectIdOrderByCreatedAtDesc(projectId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private void requireMembership(Long workspaceId, Long userId) {
        if (!memberRepository.existsByWorkspace_IdAndUser_Id(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found");
        }
    }

    private ActivityEventResponse toResponse(ActivityEvent event) {
        return new ActivityEventResponse(
                event.getId(),
                event.getWorkspace().getId(),
                event.getProjectId(),
                event.getTaskId(),
                event.getActor().getId(),
                event.getActor().getName(),
                event.getType(),
                event.getSummary(),
                event.getCreatedAt()
        );
    }
}

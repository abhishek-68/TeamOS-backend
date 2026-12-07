package com.tos.TeamOS.meeting.service;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.meeting.dto.*;
import com.tos.TeamOS.meeting.model.AttendeeStatus;
import com.tos.TeamOS.meeting.model.Meeting;
import com.tos.TeamOS.meeting.model.MeetingActionItem;
import com.tos.TeamOS.meeting.model.MeetingAttendee;
import com.tos.TeamOS.meeting.model.MeetingStatus;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.search.event.KnowledgeIndexEvent;
import com.tos.TeamOS.search.model.KnowledgeSourceType;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class MeetingServiceImpl implements MeetingService {

    private final MeetingRepository meetingRepository;
    private final MeetingAttendeeRepository attendeeRepository;
    private final MeetingActionItemRepository actionItemRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MeetingServiceImpl(
            MeetingRepository meetingRepository,
            MeetingAttendeeRepository attendeeRepository,
            MeetingActionItemRepository actionItemRepository,
            ProjectRepository projectRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.meetingRepository = meetingRepository;
        this.attendeeRepository = attendeeRepository;
        this.actionItemRepository = actionItemRepository;
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public MeetingResponse createMeeting(
            Long workspaceId,
            CreateMeetingRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        Project project = resolveProjectInWorkspace(workspaceId, request.projectId());

        Meeting meeting = new Meeting();
        meeting.setWorkspace(membership.getWorkspace());
        meeting.setProject(project);
        meeting.setOrganizer(user);
        meeting.setTitle(request.title().trim());
        meeting.setDescription(request.description());
        meeting.setAgenda(request.agenda());
        meeting.setScheduledAt(request.scheduledAt());
        meeting.setDurationMinutes(request.durationMinutes() != null ? request.durationMinutes() : 30);
        meeting.setLocationOrLink(request.locationOrLink());
        meeting.setStatus(MeetingStatus.SCHEDULED);

        Meeting saved = meetingRepository.save(meeting);

        MeetingAttendee organizerAttendee = new MeetingAttendee();
        organizerAttendee.setMeeting(saved);
        organizerAttendee.setUser(user);
        organizerAttendee.setStatus(AttendeeStatus.ACCEPTED);
        attendeeRepository.save(organizerAttendee);

        if (request.attendeeIds() != null && !request.attendeeIds().isEmpty()) {
            addInvitedAttendees(saved, user, request.attendeeIds());
        }

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                project != null ? project.getId() : null,
                null,
                user.getId(),
                ActivityType.MEETING_CREATED,
                user.getName() + " scheduled meeting \"" + saved.getTitle() + "\""
        ));
        eventPublisher.publishEvent(buildMeetingVectorEvent(saved));

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MeetingResponse> getWorkspaceMeetings(
            Long workspaceId,
            Long projectId,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        getMembership(workspaceId, user.getId());

        List<Meeting> meetings = projectId != null
                ? meetingRepository.findByWorkspace_IdAndProject_IdOrderByScheduledAtDesc(workspaceId, projectId)
                : meetingRepository.findByWorkspace_IdOrderByScheduledAtDesc(workspaceId);

        return meetings.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MeetingResponse getMeetingById(Long meetingId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        getMembership(meeting.getWorkspace().getId(), user.getId());
        return toResponse(meeting);
    }

    @Override
    @Transactional
    public MeetingResponse updateMeeting(
            Long meetingId,
            UpdateMeetingRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        Long workspaceId = meeting.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        if (request.title() == null
                && request.description() == null
                && request.agenda() == null
                && request.notes() == null
                && request.outcomes() == null
                && request.scheduledAt() == null
                && request.durationMinutes() == null
                && request.locationOrLink() == null
                && request.status() == null
                && request.projectId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide at least one field to update");
        }

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Meeting title cannot be blank");
            }
            meeting.setTitle(request.title().trim());
        }
        if (request.description() != null) meeting.setDescription(request.description());
        if (request.agenda() != null) meeting.setAgenda(request.agenda());
        if (request.notes() != null) meeting.setNotes(request.notes());
        if (request.outcomes() != null) meeting.setOutcomes(request.outcomes());
        if (request.scheduledAt() != null) meeting.setScheduledAt(request.scheduledAt());
        if (request.durationMinutes() != null) meeting.setDurationMinutes(request.durationMinutes());
        if (request.locationOrLink() != null) meeting.setLocationOrLink(request.locationOrLink());
        if (request.status() != null) meeting.setStatus(request.status());
        if (request.projectId() != null) {
            meeting.setProject(resolveProjectInWorkspace(workspaceId, request.projectId()));
        }

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                meeting.getProject() != null ? meeting.getProject().getId() : null,
                null,
                user.getId(),
                ActivityType.MEETING_UPDATED,
                user.getName() + " updated meeting \"" + meeting.getTitle() + "\""
        ));
        eventPublisher.publishEvent(buildMeetingVectorEvent(meeting));

        return toResponse(meeting);
    }

    @Override
    @Transactional
    public void deleteMeeting(Long meetingId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        Long workspaceId = meeting.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());

        boolean isAdminOrOwner = membership.getRole() == WorkspaceRole.OWNER
                || membership.getRole() == WorkspaceRole.ADMIN;
        boolean isOrganizer = meeting.getOrganizer().getId().equals(user.getId());
        if (!isAdminOrOwner && !isOrganizer) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only workspace admins, owners, or the meeting organizer can delete this meeting"
            );
        }

        Long projectId = meeting.getProject() != null ? meeting.getProject().getId() : null;
        String title = meeting.getTitle();

        actionItemRepository.deleteByMeetingId(meetingId);
        attendeeRepository.deleteByMeetingId(meetingId);
        meetingRepository.delete(meeting);

        eventPublisher.publishEvent(new TeamActivityEvent(
                workspaceId,
                projectId,
                null,
                user.getId(),
                ActivityType.MEETING_DELETED,
                user.getName() + " deleted meeting \"" + title + "\""
        ));
        eventPublisher.publishEvent(KnowledgeIndexEvent.remove(KnowledgeSourceType.MEETING, meetingId));
    }

    private KnowledgeIndexEvent buildMeetingVectorEvent(Meeting meeting) {
        Long projectId = meeting.getProject() != null ? meeting.getProject().getId() : null;
        String agenda = meeting.getAgenda() != null ? meeting.getAgenda() : "";
        String notes = meeting.getNotes() != null ? meeting.getNotes() : "";
        String outcomes = meeting.getOutcomes() != null ? meeting.getOutcomes() : "";
        String content = "Meeting [" + meeting.getStatus() + "] " + meeting.getTitle()
                + " Agenda: " + agenda + " Notes: " + notes + " Outcomes: " + outcomes;
        return KnowledgeIndexEvent.upsert(
                meeting.getWorkspace().getId(),
                projectId,
                KnowledgeSourceType.MEETING,
                meeting.getId(),
                meeting.getTitle(),
                content
        );
    }

    @Override
    @Transactional
    public MeetingResponse inviteAttendees(
            Long meetingId,
            InviteAttendeesRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        WorkspaceMember membership = getMembership(meeting.getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        addInvitedAttendees(meeting, user, request.userIds());
        return toResponse(meeting);
    }

    @Override
    @Transactional
    public MeetingAttendeeResponse updateRsvp(
            Long meetingId,
            UpdateRsvpRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        getMembership(meeting.getWorkspace().getId(), user.getId());

        MeetingAttendee attendee = attendeeRepository.findByMeeting_IdAndUser_Id(meetingId, user.getId())
                .orElseGet(() -> {
                    MeetingAttendee created = new MeetingAttendee();
                    created.setMeeting(meeting);
                    created.setUser(user);
                    return created;
                });

        attendee.setStatus(request.status());
        return toAttendeeResponse(attendeeRepository.save(attendee));
    }

    @Override
    @Transactional
    public void removeAttendee(Long meetingId, Long userId, String authenticatedEmail) {
        AppUser currentUser = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        WorkspaceMember actorMembership = getMembership(meeting.getWorkspace().getId(), currentUser.getId());

        if (meeting.getOrganizer().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Meeting organizer cannot be removed");
        }

        boolean isSelf = currentUser.getId().equals(userId);
        boolean isAdminOrOwner = actorMembership.getRole() == WorkspaceRole.OWNER
                || actorMembership.getRole() == WorkspaceRole.ADMIN;
        boolean isOrganizer = meeting.getOrganizer().getId().equals(currentUser.getId());
        if (!isSelf && !isAdminOrOwner && !isOrganizer) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the organizer, admins, or the attendee can remove this invitation"
            );
        }

        MeetingAttendee attendee = attendeeRepository.findByMeeting_IdAndUser_Id(meetingId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendee not found"));
        attendeeRepository.delete(attendee);
    }

    @Override
    @Transactional
    public MeetingActionItemResponse addActionItem(
            Long meetingId,
            CreateActionItemRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        Long workspaceId = meeting.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        AppUser assignee = resolveAssignee(workspaceId, request.assigneeId());

        MeetingActionItem item = new MeetingActionItem();
        item.setMeeting(meeting);
        item.setTitle(request.title().trim());
        item.setAssignee(assignee);
        item.setDueDate(request.dueDate());
        item.setCompleted(false);

        return toActionItemResponse(actionItemRepository.save(item));
    }

    @Override
    @Transactional
    public MeetingActionItemResponse updateActionItem(
            Long meetingId,
            Long itemId,
            UpdateActionItemRequest request,
            String authenticatedEmail) {

        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        Long workspaceId = meeting.getWorkspace().getId();
        WorkspaceMember membership = getMembership(workspaceId, user.getId());
        requireWritePermission(membership);

        MeetingActionItem item = actionItemRepository.findByIdAndMeeting_Id(itemId, meetingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action item not found"));

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Action item title cannot be blank");
            }
            item.setTitle(request.title().trim());
        }
        if (request.assigneeId() != null) {
            item.setAssignee(resolveAssignee(workspaceId, request.assigneeId()));
        }
        if (request.dueDate() != null) {
            item.setDueDate(request.dueDate());
        }
        if (request.completed() != null) {
            item.setCompleted(request.completed());
        }

        return toActionItemResponse(item);
    }

    @Override
    @Transactional
    public void deleteActionItem(Long meetingId, Long itemId, String authenticatedEmail) {
        AppUser user = getAuthenticatedUser(authenticatedEmail);
        Meeting meeting = findMeetingOrThrow(meetingId);
        WorkspaceMember membership = getMembership(meeting.getWorkspace().getId(), user.getId());
        requireWritePermission(membership);

        MeetingActionItem item = actionItemRepository.findByIdAndMeeting_Id(itemId, meetingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action item not found"));
        actionItemRepository.delete(item);
    }

    private void addInvitedAttendees(Meeting meeting, AppUser actor, List<Long> userIds) {
        Long workspaceId = meeting.getWorkspace().getId();
        Set<Long> uniqueIds = new LinkedHashSet<>(userIds);
        for (Long targetUserId : uniqueIds) {
            if (targetUserId == null || attendeeRepository.existsByMeeting_IdAndUser_Id(meeting.getId(), targetUserId)) {
                continue;
            }
            AppUser invitee = memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, targetUserId)
                    .map(WorkspaceMember::getUser)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "All invited attendees must be members of the workspace"
                    ));

            MeetingAttendee attendee = new MeetingAttendee();
            attendee.setMeeting(meeting);
            attendee.setUser(invitee);
            attendee.setStatus(AttendeeStatus.INVITED);
            attendeeRepository.save(attendee);

            eventPublisher.publishEvent(new TeamNotificationEvent(
                    invitee.getId(),
                    actor.getId(),
                    workspaceId,
                    meeting.getProject() != null ? meeting.getProject().getId() : null,
                    null,
                    NotificationType.MEETING_INVITED,
                    "Meeting invitation: " + meeting.getTitle(),
                    actor.getName() + " invited you to \"" + meeting.getTitle() + "\"."
            ));
        }
    }

    private AppUser getAuthenticatedUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private WorkspaceMember getMembership(Long workspaceId, Long userId) {
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found"));
    }

    private void requireWritePermission(WorkspaceMember member) {
        if (member.getRole() == WorkspaceRole.VIEWER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewers cannot modify meetings");
        }
    }

    private Meeting findMeetingOrThrow(Long meetingId) {
        return meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    }

    private Project resolveProjectInWorkspace(Long workspaceId, Long projectId) {
        if (projectId == null) return null;
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        if (!project.getWorkspace().getId().equals(workspaceId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project does not belong to this workspace");
        }
        return project;
    }

    private AppUser resolveAssignee(Long workspaceId, Long assigneeId) {
        if (assigneeId == null) return null;
        return memberRepository.findByWorkspace_IdAndUser_Id(workspaceId, assigneeId)
                .map(WorkspaceMember::getUser)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Assignee must be a member of the workspace"
                ));
    }

    private MeetingAttendeeResponse toAttendeeResponse(MeetingAttendee attendee) {
        return new MeetingAttendeeResponse(
                attendee.getUser().getId(),
                attendee.getUser().getName(),
                attendee.getUser().getEmail(),
                attendee.getStatus(),
                attendee.getAddedAt()
        );
    }

    private MeetingActionItemResponse toActionItemResponse(MeetingActionItem item) {
        return new MeetingActionItemResponse(
                item.getId(),
                item.getMeeting().getId(),
                item.getTitle(),
                item.getAssignee() != null ? item.getAssignee().getId() : null,
                item.getAssignee() != null ? item.getAssignee().getName() : null,
                item.getDueDate(),
                item.isCompleted(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }

    private MeetingResponse toResponse(Meeting meeting) {
        List<MeetingAttendeeResponse> attendees = meeting.getId() != null
                ? attendeeRepository.findByMeeting_IdOrderByAddedAtAsc(meeting.getId())
                        .stream().map(this::toAttendeeResponse).toList()
                : List.of();
        List<MeetingActionItemResponse> actionItems = meeting.getId() != null
                ? actionItemRepository.findByMeeting_IdOrderByCreatedAtAsc(meeting.getId())
                        .stream().map(this::toActionItemResponse).toList()
                : List.of();

        return new MeetingResponse(
                meeting.getId(),
                meeting.getWorkspace().getId(),
                meeting.getProject() != null ? meeting.getProject().getId() : null,
                meeting.getProject() != null ? meeting.getProject().getName() : null,
                meeting.getOrganizer().getId(),
                meeting.getOrganizer().getName(),
                meeting.getTitle(),
                meeting.getDescription(),
                meeting.getAgenda(),
                meeting.getNotes(),
                meeting.getOutcomes(),
                meeting.getScheduledAt(),
                meeting.getDurationMinutes(),
                meeting.getLocationOrLink(),
                meeting.getStatus(),
                attendees,
                actionItems,
                meeting.getCreatedAt(),
                meeting.getUpdatedAt()
        );
    }
}

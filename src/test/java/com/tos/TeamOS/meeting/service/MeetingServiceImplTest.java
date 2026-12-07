package com.tos.TeamOS.meeting.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.event.TeamNotificationEvent;
import com.tos.TeamOS.meeting.dto.CreateActionItemRequest;
import com.tos.TeamOS.meeting.dto.CreateMeetingRequest;
import com.tos.TeamOS.meeting.dto.MeetingActionItemResponse;
import com.tos.TeamOS.meeting.dto.MeetingAttendeeResponse;
import com.tos.TeamOS.meeting.dto.MeetingResponse;
import com.tos.TeamOS.meeting.dto.UpdateActionItemRequest;
import com.tos.TeamOS.meeting.dto.UpdateMeetingRequest;
import com.tos.TeamOS.meeting.dto.UpdateRsvpRequest;
import com.tos.TeamOS.meeting.model.AttendeeStatus;
import com.tos.TeamOS.meeting.model.Meeting;
import com.tos.TeamOS.meeting.model.MeetingActionItem;
import com.tos.TeamOS.meeting.model.MeetingAttendee;
import com.tos.TeamOS.meeting.model.MeetingStatus;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class MeetingServiceImplTest {

	@Mock
	private MeetingRepository meetingRepository;

	@Mock
	private MeetingAttendeeRepository attendeeRepository;

	@Mock
	private MeetingActionItemRepository actionItemRepository;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private MeetingServiceImpl meetingService;

	private AppUser organizer;
	private AppUser memberUser;
	private AppUser viewer;
	private Workspace workspace;
	private Meeting meeting;

	@BeforeEach
	void setUp() {
		meetingService = new MeetingServiceImpl(
				meetingRepository, attendeeRepository, actionItemRepository,
				projectRepository, memberRepository, userRepository, eventPublisher);

		organizer = createUser(1L, "Ada Lovelace", "ada@example.com");
		memberUser = createUser(2L, "Grace Hopper", "grace@example.com");
		viewer = createUser(3L, "Alan Turing", "alan@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Engineering");
		workspace.setOwner(organizer);

		meeting = new Meeting();
		meeting.setId(200L);
		meeting.setWorkspace(workspace);
		meeting.setOrganizer(organizer);
		meeting.setTitle("Sprint Planning");
		meeting.setScheduledAt(LocalDateTime.of(2026, 12, 10, 10, 0));
		meeting.setDurationMinutes(45);
		meeting.setStatus(MeetingStatus.SCHEDULED);
		meeting.setCreatedAt(LocalDateTime.now());
		meeting.setUpdatedAt(LocalDateTime.now());
	}

	@Test
	void createMeetingAddsOrganizerAndInvitesMembers() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(organizer));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, organizer, WorkspaceRole.OWNER)));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
			Meeting saved = inv.getArgument(0);
			saved.setId(200L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});
		when(attendeeRepository.existsByMeeting_IdAndUser_Id(200L, 2L)).thenReturn(false);

		MeetingResponse response = meetingService.createMeeting(
				10L,
				new CreateMeetingRequest("  Sprint Planning ", "Q4 plan", "1. Goals",
						LocalDateTime.of(2026, 12, 10, 10, 0), 45, "https://meet.local/1", null, List.of(2L)),
				"ada@example.com");

		assertEquals(200L, response.id());
		assertEquals("Sprint Planning", response.title());
		verify(eventPublisher).publishEvent(any(TeamNotificationEvent.class));
		verify(eventPublisher).publishEvent(any(TeamActivityEvent.class));
	}

	@Test
	void createMeetingRejectsViewer() {
		when(userRepository.findByEmail("alan@example.com")).thenReturn(Optional.of(viewer));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> meetingService.createMeeting(
						10L,
						new CreateMeetingRequest("Sync", null, null, LocalDateTime.now(), 30, null, null, null),
						"alan@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void updateMeetingSavesNotesAndOutcomes() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(organizer));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, organizer, WorkspaceRole.OWNER)));

		MeetingResponse updated = meetingService.updateMeeting(
				200L,
				new UpdateMeetingRequest(null, null, null, "Discussed JWT flow", "Ship Phase 4",
						null, null, null, MeetingStatus.COMPLETED, null),
				"ada@example.com");

		assertEquals("Discussed JWT flow", updated.notes());
		assertEquals("Ship Phase 4", updated.outcomes());
		assertEquals(MeetingStatus.COMPLETED, updated.status());
	}

	@Test
	void updateRsvpAllowsAnyWorkspaceMemberToRespond() {
		MeetingAttendee attendee = new MeetingAttendee();
		attendee.setMeeting(meeting);
		attendee.setUser(viewer);
		attendee.setStatus(AttendeeStatus.INVITED);
		attendee.setAddedAt(LocalDateTime.now());

		when(userRepository.findByEmail("alan@example.com")).thenReturn(Optional.of(viewer));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));
		when(attendeeRepository.findByMeeting_IdAndUser_Id(200L, 3L)).thenReturn(Optional.of(attendee));
		when(attendeeRepository.save(attendee)).thenReturn(attendee);

		MeetingAttendeeResponse response = meetingService.updateRsvp(
				200L, new UpdateRsvpRequest(AttendeeStatus.ACCEPTED), "alan@example.com");

		assertEquals(AttendeeStatus.ACCEPTED, response.status());
	}

	@Test
	void addAndToggleActionItemWorks() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(organizer));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, organizer, WorkspaceRole.OWNER)));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(actionItemRepository.save(any(MeetingActionItem.class))).thenAnswer(inv -> {
			MeetingActionItem item = inv.getArgument(0);
			item.setId(700L);
			item.setCreatedAt(LocalDateTime.now());
			item.setUpdatedAt(LocalDateTime.now());
			return item;
		});

		MeetingActionItemResponse created = meetingService.addActionItem(
				200L, new CreateActionItemRequest("Write docs", 2L, LocalDate.of(2026, 12, 12)), "ada@example.com");
		assertEquals(700L, created.id());

		MeetingActionItem stored = new MeetingActionItem();
		stored.setId(700L);
		stored.setMeeting(meeting);
		stored.setTitle("Write docs");
		stored.setAssignee(memberUser);
		stored.setCompleted(false);
		stored.setCreatedAt(LocalDateTime.now());
		stored.setUpdatedAt(LocalDateTime.now());
		when(actionItemRepository.findByIdAndMeeting_Id(700L, 200L)).thenReturn(Optional.of(stored));

		MeetingActionItemResponse toggled = meetingService.updateActionItem(
				200L, 700L, new UpdateActionItemRequest(null, null, null, true), "ada@example.com");
		assertTrue(toggled.completed());
	}

	@Test
	void deleteMeetingCleansUpActionItemsAndAttendees() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(organizer));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, organizer, WorkspaceRole.OWNER)));

		meetingService.deleteMeeting(200L, "ada@example.com");

		verify(actionItemRepository).deleteByMeetingId(200L);
		verify(attendeeRepository).deleteByMeetingId(200L);
		verify(meetingRepository).delete(meeting);
	}

	private static AppUser createUser(Long id, String name, String email) {
		AppUser user = new AppUser(name, email, "hash");
		ReflectionTestUtils.setField(user, "id", id);
		return user;
	}

	private static WorkspaceMember membership(Workspace workspace, AppUser user, WorkspaceRole role) {
		WorkspaceMember member = new WorkspaceMember();
		member.setWorkspace(workspace);
		member.setUser(user);
		member.setRole(role);
		member.setJoinedAt(LocalDateTime.now());
		return member;
	}
}

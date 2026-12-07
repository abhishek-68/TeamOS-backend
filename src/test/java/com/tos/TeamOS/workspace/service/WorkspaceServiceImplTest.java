package com.tos.TeamOS.workspace.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.repository.ActivityEventRepository;
import com.tos.TeamOS.collaboration.repository.ChatMessageRepository;
import com.tos.TeamOS.collaboration.repository.NotificationRepository;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.document.repository.DocumentVersionRepository;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.dto.AddWorkspaceMemberRequest;
import com.tos.TeamOS.workspace.dto.CreateWorkspaceRequest;
import com.tos.TeamOS.workspace.dto.TransferOwnershipRequest;
import com.tos.TeamOS.workspace.dto.UpdateMemberRoleRequest;
import com.tos.TeamOS.workspace.dto.UpdateWorkspaceRequest;
import com.tos.TeamOS.workspace.dto.WorkspaceMemberResponse;
import com.tos.TeamOS.workspace.dto.WorkspaceResponse;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import com.tos.TeamOS.workspace.repository.WorkspaceRepository;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceImplTest {

	@Mock
	private WorkspaceRepository workspaceRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskCommentRepository taskCommentRepository;

	@Mock
	private ActivityEventRepository activityEventRepository;

	@Mock
	private NotificationRepository notificationRepository;

	@Mock
	private ChatMessageRepository chatMessageRepository;

	@Mock
	private MeetingActionItemRepository meetingActionItemRepository;

	@Mock
	private MeetingAttendeeRepository meetingAttendeeRepository;

	@Mock
	private MeetingRepository meetingRepository;

	@Mock
	private DocumentVersionRepository documentVersionRepository;

	@Mock
	private DocumentRepository documentRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private WorkspaceServiceImpl workspaceService;

	private AppUser owner;
	private AppUser admin;
	private AppUser memberUser;
	private Workspace workspace;

	@BeforeEach
	void setUp() {
		workspaceService = new WorkspaceServiceImpl(
				workspaceRepository, memberRepository, projectRepository,
				taskRepository, taskCommentRepository,
				activityEventRepository, notificationRepository, chatMessageRepository,
				meetingActionItemRepository, meetingAttendeeRepository, meetingRepository,
				documentVersionRepository, documentRepository,
				userRepository, eventPublisher);

		owner = createUser(1L, "Owner", "owner@example.com");
		admin = createUser(2L, "Admin", "admin@example.com");
		memberUser = createUser(3L, "Member", "member@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Team");
		workspace.setDescription("Workspace description");
		workspace.setOwner(owner);
		workspace.setCreatedAt(LocalDateTime.now());
		workspace.setUpdatedAt(LocalDateTime.now());
	}

	@Test
	void createWorkspaceCreatesOwnerMembership() {
		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(workspaceRepository.save(any(Workspace.class))).thenAnswer(inv -> {
			Workspace saved = inv.getArgument(0);
			saved.setId(10L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		WorkspaceResponse response = workspaceService.createWorkspace(
				new CreateWorkspaceRequest("  Core Team ", "Workspace description"),
				"owner@example.com");

		assertEquals(10L, response.id());
		assertEquals("Core Team", response.name());
		assertEquals(1L, response.ownerId());

		ArgumentCaptor<WorkspaceMember> memberCaptor = ArgumentCaptor.forClass(WorkspaceMember.class);
		verify(memberRepository).save(memberCaptor.capture());
		assertEquals(WorkspaceRole.OWNER, memberCaptor.getValue().getRole());
		assertEquals(owner, memberCaptor.getValue().getUser());
	}

	@Test
	void getWorkspaceByIdReturnsNotFoundWhenUserIsNotMember() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(Optional.empty());

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.getWorkspaceById(10L, "member@example.com"));

		assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
	}

	@Test
	void updateWorkspaceRejectsPlainMember() {
		WorkspaceMember membership = membership(workspace, memberUser, WorkspaceRole.MEMBER);
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(Optional.of(membership));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.updateWorkspace(10L, new UpdateWorkspaceRequest("New Name", null),
						"member@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void updateWorkspaceRejectsEmptyPayload() {
		WorkspaceMember membership = membership(workspace, owner, WorkspaceRole.OWNER);
		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(membership));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.updateWorkspace(10L, new UpdateWorkspaceRequest(null, null),
						"owner@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void addMemberNormalizesEmailAndAddsAsMember() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);
		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(false);
		when(memberRepository.save(any(WorkspaceMember.class))).thenAnswer(inv -> {
			WorkspaceMember m = inv.getArgument(0);
			m.setJoinedAt(LocalDateTime.now());
			return m;
		});

		WorkspaceMemberResponse response = workspaceService.addMember(
				10L, new AddWorkspaceMemberRequest("  Member@Example.com "), "owner@example.com");

		assertEquals(3L, response.userId());
		assertEquals(WorkspaceRole.MEMBER, response.role());
	}

	@Test
	void addMemberRejectsDuplicateMemberWithConflict() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);
		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(true);

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.addMember(10L, new AddWorkspaceMemberRequest("member@example.com"),
						"owner@example.com"));

		assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
	}

	@Test
	void adminCannotPromoteMemberToAdmin() {
		WorkspaceMember actor = membership(workspace, admin, WorkspaceRole.ADMIN);
		WorkspaceMember target = membership(workspace, memberUser, WorkspaceRole.MEMBER);

		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L)).thenReturn(Optional.of(actor));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(Optional.of(target));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.updateMemberRole(10L, 3L,
						new UpdateMemberRoleRequest(WorkspaceRole.ADMIN), "admin@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void memberCanRemoveSelfFromWorkspace() {
		WorkspaceMember self = membership(workspace, memberUser, WorkspaceRole.MEMBER);

		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L)).thenReturn(Optional.of(self));

		workspaceService.removeMember(10L, 3L, "member@example.com");

		verify(memberRepository).delete(self);
	}

	@Test
	void ownerCannotBeRemoved() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);

		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.removeMember(10L, 1L, "owner@example.com"));

		assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
	}

	@Test
	void getMyWorkspacesReturnsAllWorkspacesForUser() {
		WorkspaceMember m = membership(workspace, memberUser, WorkspaceRole.MEMBER);
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(memberRepository.findByUser_Id(3L)).thenReturn(List.of(m));

		List<WorkspaceResponse> result = workspaceService.getMyWorkspaces("member@example.com");

		assertEquals(1, result.size());
		assertEquals("Core Team", result.get(0).name());
	}

	@Test
	void transferOwnershipUpdatesOwnerAndDemotesPreviousOwnerToAdmin() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);
		WorkspaceMember target = membership(workspace, admin, WorkspaceRole.ADMIN);

		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L)).thenReturn(Optional.of(target));

		WorkspaceResponse response = workspaceService.transferOwnership(
				10L, new TransferOwnershipRequest(2L), "owner@example.com");

		assertEquals(2L, response.ownerId());
		assertEquals(admin, workspace.getOwner());
		assertEquals(WorkspaceRole.ADMIN, actor.getRole());
		assertEquals(WorkspaceRole.OWNER, target.getRole());
	}

	@Test
	void transferOwnershipRejectsNonOwner() {
		WorkspaceMember actor = membership(workspace, admin, WorkspaceRole.ADMIN);

		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L)).thenReturn(Optional.of(actor));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.transferOwnership(
						10L, new TransferOwnershipRequest(3L), "admin@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void transferOwnershipRejectsSelfTransfer() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);

		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.transferOwnership(
						10L, new TransferOwnershipRequest(1L), "owner@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void transferOwnershipReturnsNotFoundWhenTargetNotMember() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);

		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 99L)).thenReturn(Optional.empty());

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.transferOwnership(
						10L, new TransferOwnershipRequest(99L), "owner@example.com"));

		assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
	}

	@Test
	void deleteWorkspaceDeletesProjectsMembersAndWorkspaceForOwner() {
		WorkspaceMember actor = membership(workspace, owner, WorkspaceRole.OWNER);

		when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(Optional.of(actor));

		workspaceService.deleteWorkspace(10L, "owner@example.com");

		verify(meetingActionItemRepository).deleteByWorkspaceId(10L);
		verify(meetingAttendeeRepository).deleteByWorkspaceId(10L);
		verify(meetingRepository).deleteByWorkspaceId(10L);
		verify(documentVersionRepository).deleteByWorkspaceId(10L);
		verify(documentRepository).deleteByWorkspaceId(10L);
		verify(chatMessageRepository).deleteByWorkspaceId(10L);
		verify(activityEventRepository).deleteByWorkspaceId(10L);
		verify(notificationRepository).deleteByWorkspaceId(10L);
		verify(taskCommentRepository).deleteByWorkspaceId(10L);
		verify(taskRepository).clearParentTaskByWorkspaceId(10L);
		verify(taskRepository).deleteByWorkspaceId(10L);
		verify(projectRepository).deleteByWorkspace_Id(10L);
		verify(memberRepository).deleteByWorkspace_Id(10L);
		verify(workspaceRepository).delete(workspace);
	}

	@Test
	void deleteWorkspaceRejectsAdmin() {
		WorkspaceMember actor = membership(workspace, admin, WorkspaceRole.ADMIN);

		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L)).thenReturn(Optional.of(actor));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> workspaceService.deleteWorkspace(10L, "admin@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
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

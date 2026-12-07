package com.tos.TeamOS.project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.dto.CreateProjectRequest;
import com.tos.TeamOS.project.dto.ProjectResponse;
import com.tos.TeamOS.project.dto.UpdateProjectRequest;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.model.ProjectStatus;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class ProjectServiceImplTest {

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskCommentRepository taskCommentRepository;

	@Mock
	private MeetingRepository meetingRepository;

	@Mock
	private DocumentRepository documentRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private ProjectServiceImpl projectService;

	private AppUser admin;
	private AppUser viewer;
	private Workspace workspace;
	private Project project;

	@BeforeEach
	void setUp() {
		projectService = new ProjectServiceImpl(
				projectRepository, taskRepository, taskCommentRepository,
				meetingRepository, documentRepository, memberRepository, userRepository, eventPublisher);

		admin = createUser(1L, "Admin", "admin@example.com");
		viewer = createUser(2L, "Viewer", "viewer@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Team");
		workspace.setOwner(admin);

		project = new Project();
		project.setId(100L);
		project.setName("API v1");
		project.setDescription("Initial build");
		project.setWorkspace(workspace);
		project.setCreatedBy(admin);
		project.setStatus(ProjectStatus.PLANNING);
		project.setStartDate(LocalDate.of(2026, 12, 1));
		project.setDueDate(LocalDate.of(2026, 12, 31));
		project.setCreatedAt(LocalDateTime.now());
		project.setUpdatedAt(LocalDateTime.now());
	}

	@Test
	void createProjectSavesInPlanningStatusForAdmin() {
		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));
		when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
			Project saved = inv.getArgument(0);
			saved.setId(100L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		ProjectResponse response = projectService.createProject(
				10L,
				new CreateProjectRequest("  API v1 ", "Initial build",
						LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
				"admin@example.com");

		assertEquals(100L, response.id());
		assertEquals("API v1", response.name());
		assertEquals(ProjectStatus.PLANNING, response.status());
		assertEquals(10L, response.workspaceId());
	}

	@Test
	void createProjectRejectsDueDateBeforeStartDate() {
		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> projectService.createProject(
						10L,
						new CreateProjectRequest("API v1", null,
								LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 5)),
						"admin@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void createProjectRejectsViewer() {
		when(userRepository.findByEmail("viewer@example.com")).thenReturn(Optional.of(viewer));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> projectService.createProject(
						10L,
						new CreateProjectRequest("API v1", null, null, null),
						"viewer@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void getWorkspaceProjectsAllowsAnyMember() {
		when(userRepository.findByEmail("viewer@example.com")).thenReturn(Optional.of(viewer));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));
		when(projectRepository.findByWorkspace_Id(10L)).thenReturn(List.of(project));

		List<ProjectResponse> projects = projectService.getWorkspaceProjects(10L, "viewer@example.com");

		assertEquals(1, projects.size());
		assertEquals("API v1", projects.get(0).name());
	}

	@Test
	void updateProjectRejectsInvalidDateRangeAfterPartialUpdate() {
		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> projectService.updateProject(
						100L,
						new UpdateProjectRequest(null, null, null, null, LocalDate.of(2026, 11, 1)),
						"admin@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void updateProjectUpdatesStatusAndName() {
		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));

		ProjectResponse updated = projectService.updateProject(
				100L,
				new UpdateProjectRequest("API v2", null, ProjectStatus.ACTIVE, null, null),
				"admin@example.com");

		assertEquals("API v2", updated.name());
		assertEquals(ProjectStatus.ACTIVE, updated.status());
	}

	@Test
	void deleteProjectDeletesWhenAdmin() {
		when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));

		projectService.deleteProject(100L, "admin@example.com");

		verify(meetingRepository).clearProjectByProjectId(100L);
		verify(documentRepository).clearProjectByProjectId(100L);
		verify(taskCommentRepository).deleteByProjectId(100L);
		verify(taskRepository).clearParentTaskByProjectId(100L);
		verify(taskRepository).deleteByProjectId(100L);
		verify(projectRepository).delete(project);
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

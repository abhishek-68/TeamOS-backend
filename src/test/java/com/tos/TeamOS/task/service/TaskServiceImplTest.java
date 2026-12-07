package com.tos.TeamOS.task.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.task.dto.AssignTaskRequest;
import com.tos.TeamOS.task.dto.CreateTaskCommentRequest;
import com.tos.TeamOS.task.dto.CreateTaskRequest;
import com.tos.TeamOS.task.dto.TaskCommentResponse;
import com.tos.TeamOS.task.dto.TaskResponse;
import com.tos.TeamOS.task.dto.UpdateTaskRequest;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskComment;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.repository.TaskCommentRepository;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class TaskServiceImplTest {

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private TaskCommentRepository commentRepository;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private TaskServiceImpl taskService;

	private AppUser admin;
	private AppUser memberUser;
	private AppUser viewer;
	private Workspace workspace;
	private Project project;
	private Task task;

	@BeforeEach
	void setUp() {
		taskService = new TaskServiceImpl(
				taskRepository, commentRepository, projectRepository,
				memberRepository, userRepository, eventPublisher);

		admin = createUser(1L, "Admin", "admin@example.com");
		memberUser = createUser(2L, "Member", "member@example.com");
		viewer = createUser(3L, "Viewer", "viewer@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Team");
		workspace.setOwner(admin);

		project = new Project();
		project.setId(100L);
		project.setName("TeamOS");
		project.setWorkspace(workspace);
		project.setCreatedBy(admin);

		task = new Task();
		task.setId(1000L);
		task.setTitle("Build Task API");
		task.setDescription("Implement CRUD, comments, subtasks");
		task.setProject(project);
		task.setCreatedBy(memberUser);
		task.setStatus(TaskStatus.TODO);
		task.setPriority(TaskPriority.HIGH);
		task.setDueDate(LocalDate.of(2026, 12, 20));
		task.setCreatedAt(LocalDateTime.now());
		task.setUpdatedAt(LocalDateTime.now());
	}

	@Test
	void createTaskDefaultsToTodoAndMediumPriorityWhenUnspecified() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
			Task saved = inv.getArgument(0);
			saved.setId(1001L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		TaskResponse response = taskService.createTask(
				100L,
				new CreateTaskRequest("  Write docs ", "Add API docs", null, null, null, null),
				"member@example.com");

		assertEquals(1001L, response.id());
		assertEquals("Write docs", response.title());
		assertEquals(TaskStatus.TODO, response.status());
		assertEquals(TaskPriority.MEDIUM, response.priority());
		assertNull(response.assigneeId());
	}

	@Test
	void createTaskRejectsViewer() {
		when(userRepository.findByEmail("viewer@example.com")).thenReturn(Optional.of(viewer));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> taskService.createTask(
						100L,
						new CreateTaskRequest("Task", null, null, null, null, null),
						"viewer@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void getProjectTasksAppliesFilters() {
		when(userRepository.findByEmail("viewer@example.com")).thenReturn(Optional.of(viewer));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 3L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));
		when(taskRepository.findByProjectWithFilters(100L, TaskStatus.TODO, TaskPriority.HIGH, 2L, "API"))
				.thenReturn(List.of(task));

		List<TaskResponse> result = taskService.getProjectTasks(
				100L, TaskStatus.TODO, TaskPriority.HIGH, 2L, " API ", "viewer@example.com");

		assertEquals(1, result.size());
		assertEquals("Build Task API", result.get(0).title());
	}

	@Test
	void updateTaskUpdatesTitleStatusPriorityAndDueDate() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));

		TaskResponse updated = taskService.updateTask(
				1000L,
				new UpdateTaskRequest("Updated Title", null, TaskStatus.IN_PROGRESS, TaskPriority.URGENT,
						LocalDate.of(2026, 12, 25)),
				"member@example.com");

		assertEquals("Updated Title", updated.title());
		assertEquals(TaskStatus.IN_PROGRESS, updated.status());
		assertEquals(TaskPriority.URGENT, updated.priority());
		assertEquals(LocalDate.of(2026, 12, 25), updated.dueDate());
	}

	@Test
	void assignTaskValidatesWorkspaceMembership() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 99L)).thenReturn(Optional.empty());

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> taskService.assignTask(1000L, new AssignTaskRequest(99L), "member@example.com"));

		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
	}

	@Test
	void assignTaskSetsAssigneeWhenMemberExists() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, admin, WorkspaceRole.ADMIN)));

		TaskResponse response = taskService.assignTask(1000L, new AssignTaskRequest(1L), "member@example.com");

		assertEquals(1L, response.assigneeId());
		assertEquals("Admin", response.assigneeName());
	}

	@Test
	void createSubtaskLinksParentTask() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
			Task saved = inv.getArgument(0);
			saved.setId(1002L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		TaskResponse response = taskService.createSubtask(
				1000L,
				new CreateTaskRequest("Subtask 1", null, TaskPriority.LOW, null, null, null),
				"member@example.com");

		assertEquals(1002L, response.id());
		assertEquals(1000L, response.parentTaskId());
		assertEquals(100L, response.projectId());
	}

	@Test
	void deleteTaskRemovesCommentsAndSubtasksBottomUp() {
		Task subtask = new Task();
		subtask.setId(1002L);
		subtask.setProject(project);
		subtask.setParentTask(task);
		subtask.setCreatedBy(memberUser);

		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(taskRepository.findByParentTask_IdIn(List.of(1000L))).thenReturn(List.of(subtask));
		when(taskRepository.findByParentTask_IdIn(List.of(1002L))).thenReturn(List.of());

		taskService.deleteTask(1000L, "member@example.com");

		verify(commentRepository).deleteByTask_IdIn(List.of(1002L, 1000L));
		InOrder inOrder = Mockito.inOrder(taskRepository);
		inOrder.verify(taskRepository).delete(subtask);
		inOrder.verify(taskRepository).delete(task);
	}

	@Test
	void addAndDeleteCommentEnforcesAuthorOrAdminRule() {
		when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(memberUser));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(task));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, memberUser, WorkspaceRole.MEMBER)));
		when(commentRepository.save(any(TaskComment.class))).thenAnswer(inv -> {
			TaskComment saved = inv.getArgument(0);
			saved.setId(500L);
			saved.setCreatedAt(LocalDateTime.now());
			saved.setUpdatedAt(LocalDateTime.now());
			return saved;
		});

		TaskCommentResponse created = taskService.addComment(
				1000L, new CreateTaskCommentRequest("  Looks good! "), "member@example.com");
		assertEquals("Looks good!", created.content());

		TaskComment adminsComment = new TaskComment();
		adminsComment.setId(501L);
		adminsComment.setTask(task);
		adminsComment.setAuthor(admin);
		when(commentRepository.findByIdAndTask_Id(501L, 1000L)).thenReturn(Optional.of(adminsComment));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> taskService.deleteComment(1000L, 501L, "member@example.com"));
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

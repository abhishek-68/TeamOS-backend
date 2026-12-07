package com.tos.TeamOS.ai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.ai.dto.AiAnswerResponse;
import com.tos.TeamOS.ai.dto.AiQuestionRequest;
import com.tos.TeamOS.ai.dto.BreakdownTaskRequest;
import com.tos.TeamOS.ai.dto.MeetingSummaryResponse;
import com.tos.TeamOS.ai.dto.ProjectInsightsResponse;
import com.tos.TeamOS.ai.dto.SummarizeMeetingRequest;
import com.tos.TeamOS.ai.dto.TaskBreakdownResponse;
import com.tos.TeamOS.ai.dto.TaskSuggestionRequest;
import com.tos.TeamOS.ai.dto.TaskSuggestionResponse;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.document.repository.DocumentRepository;
import com.tos.TeamOS.meeting.model.Meeting;
import com.tos.TeamOS.meeting.model.MeetingActionItem;
import com.tos.TeamOS.meeting.model.MeetingStatus;
import com.tos.TeamOS.meeting.repository.MeetingActionItemRepository;
import com.tos.TeamOS.meeting.repository.MeetingAttendeeRepository;
import com.tos.TeamOS.meeting.repository.MeetingRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.model.ProjectStatus;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.task.model.Task;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.repository.TaskRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.model.WorkspaceMember;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;

@ExtendWith(MockitoExtension.class)
class TeamPilotAiServiceImplTest {

	@Mock
	private AiClient aiClient;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private TaskRepository taskRepository;

	@Mock
	private MeetingRepository meetingRepository;

	@Mock
	private MeetingAttendeeRepository attendeeRepository;

	@Mock
	private MeetingActionItemRepository actionItemRepository;

	@Mock
	private DocumentRepository documentRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private UserRepository userRepository;

	private TeamPilotAiServiceImpl aiService;

	private AppUser owner;
	private AppUser viewer;
	private Workspace workspace;
	private Project project;

	@BeforeEach
	void setUp() {
		aiService = new TeamPilotAiServiceImpl(
				aiClient, projectRepository, taskRepository,
				meetingRepository, attendeeRepository, actionItemRepository,
				documentRepository, memberRepository, userRepository);

		owner = createUser(1L, "Ada Lovelace", "ada@example.com");
		viewer = createUser(2L, "Alan Turing", "alan@example.com");

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Core Team");
		workspace.setOwner(owner);

		project = new Project();
		project.setId(100L);
		project.setName("TeamOS");
		project.setStatus(ProjectStatus.ACTIVE);
		project.setWorkspace(workspace);
		project.setCreatedBy(owner);
	}

	@Test
	void analyzeProjectComputesMetricsAndDetectsRisksLocally() {
		Task overdueTask = createTask(1000L, "Fix payment webhook", TaskStatus.IN_PROGRESS,
				TaskPriority.URGENT, LocalDate.now().minusDays(2), null);
		Task doneTask = createTask(1001L, "Setup MySQL", TaskStatus.DONE,
				TaskPriority.MEDIUM, LocalDate.now().minusDays(5), owner);

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(owner));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(taskRepository.findByProject_Id(100L)).thenReturn(List.of(overdueTask, doneTask));
		when(aiClient.generateStructuredJson(anyString(), anyString(), any())).thenReturn(Optional.empty());

		ProjectInsightsResponse insights = aiService.analyzeProject(100L, "ada@example.com");

		assertEquals("local-heuristic", insights.provider());
		assertEquals(2, insights.totalTasks());
		assertEquals(1, insights.doneTasks());
		assertEquals(1, insights.overdueTasks());
		assertEquals(1, insights.unassignedHighPriorityTasks());
		assertEquals(50, insights.completionPercentage());
		assertEquals(1, insights.delayedOrAtRiskTasks().size());
		assertFalse(insights.risks().isEmpty());
	}

	@Test
	void askProjectQuestionAnswersOverdueQueries() {
		Task overdueTask = createTask(1000L, "Fix payment webhook", TaskStatus.TODO,
				TaskPriority.HIGH, LocalDate.now().minusDays(1), owner);

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(owner));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(taskRepository.findByProject_Id(100L)).thenReturn(List.of(overdueTask));
		when(meetingRepository.findByWorkspace_IdAndProject_IdOrderByScheduledAtDesc(10L, 100L)).thenReturn(List.of());
		when(documentRepository.searchWorkspaceDocuments(10L, 100L, null)).thenReturn(List.of());
		when(aiClient.generateStructuredJson(anyString(), anyString(), any())).thenReturn(Optional.empty());

		AiAnswerResponse response = aiService.askProjectQuestion(
				100L, new AiQuestionRequest("Which tasks are overdue?"), "ada@example.com");

		assertEquals(List.of(1000L), response.referencedTaskIds());
		assertTrue(response.answer().contains("Fix payment webhook"));
	}

	@Test
	void summarizeMeetingExtractsAndPersistsActionItems() {
		Meeting meeting = new Meeting();
		meeting.setId(200L);
		meeting.setWorkspace(workspace);
		meeting.setOrganizer(owner);
		meeting.setTitle("Release Sync");
		meeting.setStatus(MeetingStatus.COMPLETED);
		meeting.setScheduledAt(LocalDateTime.now());
		meeting.setNotes("- Ada will fix the JWT expiration edge case\n- Need to update Postman docs");

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(owner));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(attendeeRepository.findByMeeting_IdOrderByAddedAtAsc(200L)).thenReturn(List.of());
		when(memberRepository.findByWorkspace_Id(10L))
				.thenReturn(List.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(aiClient.generateStructuredJson(anyString(), anyString(), any())).thenReturn(Optional.empty());
		when(actionItemRepository.save(any(MeetingActionItem.class))).thenAnswer(inv -> inv.getArgument(0));

		MeetingSummaryResponse summary = aiService.summarizeMeeting(
				200L, new SummarizeMeetingRequest(true), "ada@example.com");

		assertEquals(2, summary.extractedActionItems().size());
		assertEquals(2, summary.createdActionItemsCount());
		assertEquals(1L, summary.extractedActionItems().get(0).suggestedAssigneeId());
	}

	@Test
	void summarizeMeetingWithCreateFlagRejectsViewer() {
		Meeting meeting = new Meeting();
		meeting.setId(200L);
		meeting.setWorkspace(workspace);
		meeting.setOrganizer(owner);

		when(userRepository.findByEmail("alan@example.com")).thenReturn(Optional.of(viewer));
		when(meetingRepository.findById(200L)).thenReturn(Optional.of(meeting));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 2L))
				.thenReturn(Optional.of(membership(workspace, viewer, WorkspaceRole.VIEWER)));

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> aiService.summarizeMeeting(200L, new SummarizeMeetingRequest(true), "alan@example.com"));

		assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
	}

	@Test
	void suggestTaskInfersUrgencyAndSubtasks() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(owner));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(taskRepository.findByProject_Id(100L)).thenReturn(List.of());
		when(aiClient.generateStructuredJson(anyString(), anyString(), any())).thenReturn(Optional.empty());

		TaskSuggestionResponse response = aiService.suggestTask(
				100L, new TaskSuggestionRequest("urgent fix for production login crash"), "ada@example.com");

		assertEquals(TaskPriority.URGENT, response.recommendedPriority());
		assertFalse(response.suggestedSubtasks().isEmpty());
	}

	@Test
	void breakdownTaskPersistsSubtasksWhenRequested() {
		Task parent = createTask(1000L, "Implement OAuth2 SSO", TaskStatus.TODO,
				TaskPriority.HIGH, LocalDate.now().plusDays(7), owner);

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(owner));
		when(taskRepository.findById(1000L)).thenReturn(Optional.of(parent));
		when(memberRepository.findByWorkspace_IdAndUser_Id(10L, 1L))
				.thenReturn(Optional.of(membership(workspace, owner, WorkspaceRole.OWNER)));
		when(aiClient.generateStructuredJson(anyString(), anyString(), any())).thenReturn(Optional.empty());
		when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
			Task t = inv.getArgument(0);
			t.setId(2000L);
			return t;
		});

		TaskBreakdownResponse response = aiService.breakdownTask(
				1000L, new BreakdownTaskRequest(true), "ada@example.com");

		assertEquals(4, response.suggestedSubtasks().size());
		assertEquals(4, response.createdSubtaskIds().size());
		verify(taskRepository, org.mockito.Mockito.times(4)).save(any(Task.class));
	}

	private Task createTask(
			Long id, String title, TaskStatus status, TaskPriority priority, LocalDate dueDate, AppUser assignee) {
		Task task = new Task();
		task.setId(id);
		task.setTitle(title);
		task.setProject(project);
		task.setCreatedBy(owner);
		task.setAssignee(assignee);
		task.setStatus(status);
		task.setPriority(priority);
		task.setDueDate(dueDate);
		return task;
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

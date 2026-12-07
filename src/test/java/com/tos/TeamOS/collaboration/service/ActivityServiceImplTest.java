package com.tos.TeamOS.collaboration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;
import com.tos.TeamOS.collaboration.dto.ActivityEventResponse;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;
import com.tos.TeamOS.collaboration.model.ActivityEvent;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.collaboration.repository.ActivityEventRepository;
import com.tos.TeamOS.project.model.Project;
import com.tos.TeamOS.project.repository.ProjectRepository;
import com.tos.TeamOS.workspace.model.Workspace;
import com.tos.TeamOS.workspace.repository.WorkspaceMemberRepository;
import com.tos.TeamOS.workspace.repository.WorkspaceRepository;

@ExtendWith(MockitoExtension.class)
class ActivityServiceImplTest {

	@Mock
	private ActivityEventRepository activityRepository;

	@Mock
	private WorkspaceRepository workspaceRepository;

	@Mock
	private WorkspaceMemberRepository memberRepository;

	@Mock
	private ProjectRepository projectRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private SimpMessagingTemplate messagingTemplate;

	private ActivityServiceImpl activityService;

	private AppUser user;
	private Workspace workspace;
	private Project project;

	@BeforeEach
	void setUp() {
		activityService = new ActivityServiceImpl(
				activityRepository, workspaceRepository, memberRepository,
				projectRepository, userRepository, messagingTemplate);

		user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		ReflectionTestUtils.setField(user, "id", 1L);

		workspace = new Workspace();
		workspace.setId(10L);
		workspace.setName("Engineering");
		workspace.setOwner(user);

		project = new Project();
		project.setId(100L);
		project.setName("TeamOS");
		project.setWorkspace(workspace);
	}

	@Test
	void recordActivitySavesAndBroadcastsToWorkspaceTopic() {
		when(workspaceRepository.findById(10L)).thenReturn(Optional.of(workspace));
		when(userRepository.findById(1L)).thenReturn(Optional.of(user));
		when(activityRepository.save(any(ActivityEvent.class))).thenAnswer(inv -> {
			ActivityEvent saved = inv.getArgument(0);
			saved.setId(500L);
			saved.setCreatedAt(LocalDateTime.now());
			return saved;
		});

		ActivityEventResponse response = activityService.recordActivity(new TeamActivityEvent(
				10L, 100L, null, 1L, ActivityType.PROJECT_CREATED, "Ada created TeamOS"));

		assertEquals(500L, response.id());
		assertEquals(ActivityType.PROJECT_CREATED, response.type());
		verify(messagingTemplate).convertAndSend(eq("/topic/workspaces/10/activity"), eq(response));
	}

	@Test
	void getWorkspaceActivityRejectsNonMembers() {
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
		when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(false);

		ResponseStatusException ex = assertThrows(ResponseStatusException.class,
				() -> activityService.getWorkspaceActivity(10L, "ada@example.com"));

		assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
	}

	@Test
	void getProjectActivityReturnsEventsForMember() {
		ActivityEvent event = new ActivityEvent();
		event.setId(501L);
		event.setWorkspace(workspace);
		event.setProjectId(100L);
		event.setActor(user);
		event.setType(ActivityType.TASK_CREATED);
		event.setSummary("Ada created a task");
		event.setCreatedAt(LocalDateTime.now());

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
		when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
		when(memberRepository.existsByWorkspace_IdAndUser_Id(10L, 1L)).thenReturn(true);
		when(activityRepository.findTop50ByProjectIdOrderByCreatedAtDesc(100L)).thenReturn(List.of(event));

		List<ActivityEventResponse> result = activityService.getProjectActivity(100L, "ada@example.com");

		assertEquals(1, result.size());
		assertEquals("Ada created a task", result.get(0).summary());
	}
}

package com.tos.TeamOS.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.security.JwtConfiguration;
import com.tos.TeamOS.auth.security.SecurityApiExceptionHandler;
import com.tos.TeamOS.auth.security.SecurityConfiguration;
import com.tos.TeamOS.auth.service.JwtService;
import com.tos.TeamOS.task.dto.TaskCommentResponse;
import com.tos.TeamOS.task.dto.TaskResponse;
import com.tos.TeamOS.task.model.TaskPriority;
import com.tos.TeamOS.task.model.TaskStatus;
import com.tos.TeamOS.task.service.TaskService;

@WebMvcTest(
		controllers = TaskController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		TaskControllerTest.TestSecurityConfig.class})
class TaskControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private TaskService taskService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void createTaskReturnsCreated() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
		TaskResponse response = new TaskResponse(
				1000L, "Implement Task API", "Full CRUD", 100L, 1L, 10L, "Ada Lovelace",
				null, null, null, TaskStatus.TODO, TaskPriority.HIGH, LocalDate.of(2026, 12, 20),
				0L, 0L, now, now);

		when(taskService.createTask(eq(100L), any(), eq("ada@example.com"))).thenReturn(response);

		mockMvc.perform(post("/api/v1/projects/100/tasks")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Implement Task API",
								  "description": "Full CRUD",
								  "priority": "HIGH",
								  "dueDate": "2026-12-20"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(1000))
				.andExpect(jsonPath("$.status").value("TODO"))
				.andExpect(jsonPath("$.priority").value("HIGH"));
	}

	@Test
	void getProjectTasksForwardsFilterParams() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
		TaskResponse response = new TaskResponse(
				1000L, "Implement Task API", "Full CRUD", 100L, 1L, 10L, "Ada Lovelace",
				10L, "Ada Lovelace", null, TaskStatus.IN_PROGRESS, TaskPriority.URGENT, null,
				1L, 2L, now, now);

		when(taskService.getProjectTasks(100L, TaskStatus.IN_PROGRESS, TaskPriority.URGENT, 10L, "Task",
				"ada@example.com")).thenReturn(List.of(response));

		mockMvc.perform(get("/api/v1/projects/100/tasks")
						.param("status", "IN_PROGRESS")
						.param("priority", "URGENT")
						.param("assigneeId", "10")
						.param("search", "Task")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(1000))
				.andExpect(jsonPath("$[0].subtaskCount").value(1))
				.andExpect(jsonPath("$[0].commentCount").value(2));
	}

	@Test
	void assignTaskReturnsUpdatedTask() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
		TaskResponse response = new TaskResponse(
				1000L, "Implement Task API", "Full CRUD", 100L, 1L, 10L, "Ada Lovelace",
				20L, "Grace Hopper", null, TaskStatus.TODO, TaskPriority.MEDIUM, null,
				0L, 0L, now, now);

		when(taskService.assignTask(eq(1000L), any(), eq("ada@example.com"))).thenReturn(response);

		mockMvc.perform(patch("/api/v1/tasks/1000/assign")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "assigneeId": 20
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assigneeId").value(20))
				.andExpect(jsonPath("$.assigneeName").value("Grace Hopper"));
	}

	@Test
	void addCommentReturnsCreatedAndDeleteCommentReturnsNoContent() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
		TaskCommentResponse comment = new TaskCommentResponse(
				500L, 1000L, 10L, "Ada Lovelace", "Ready for review", now, now);
		when(taskService.addComment(eq(1000L), any(), eq("ada@example.com"))).thenReturn(comment);

		mockMvc.perform(post("/api/v1/tasks/1000/comments")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "content": "Ready for review"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(500))
				.andExpect(jsonPath("$.content").value("Ready for review"));

		mockMvc.perform(delete("/api/v1/tasks/1000/comments/500")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(taskService).deleteComment(1000L, 500L, "ada@example.com");
	}

	@Test
	void createSubtaskForbiddenPreserves403Status() throws Exception {
		when(taskService.createSubtask(eq(1000L), any(), eq("ada@example.com")))
				.thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Viewers cannot modify tasks"));

		mockMvc.perform(post("/api/v1/tasks/1000/subtasks")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Subtask"
								}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.message").value("Viewers cannot modify tasks"));
	}
}

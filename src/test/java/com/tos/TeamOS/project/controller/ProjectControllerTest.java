package com.tos.TeamOS.project.controller;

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
import com.tos.TeamOS.project.dto.ProjectResponse;
import com.tos.TeamOS.project.model.ProjectStatus;
import com.tos.TeamOS.project.service.ProjectService;

@WebMvcTest(
		controllers = ProjectController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		ProjectControllerTest.TestSecurityConfig.class})
class ProjectControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ProjectService projectService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void createProjectReturnsCreated() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 3, 10, 0);
		ProjectResponse response = new ProjectResponse(
				100L, "Launch", "Q4 launch", 1L, 10L, "Ada Lovelace",
				ProjectStatus.PLANNING, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), now, now);
		when(projectService.createProject(eq(1L), any(), eq("ada@example.com"))).thenReturn(response);

		mockMvc.perform(post("/api/v1/workspaces/1/projects")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Launch",
								  "description": "Q4 launch",
								  "startDate": "2026-12-01",
								  "dueDate": "2026-12-31"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(100))
				.andExpect(jsonPath("$.status").value("PLANNING"));
	}

	@Test
	void getWorkspaceProjectsReturnsList() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 3, 10, 0);
		ProjectResponse response = new ProjectResponse(
				100L, "Launch", "Q4 launch", 1L, 10L, "Ada Lovelace",
				ProjectStatus.ACTIVE, null, null, now, now);
		when(projectService.getWorkspaceProjects(1L, "ada@example.com")).thenReturn(List.of(response));

		mockMvc.perform(get("/api/v1/workspaces/1/projects")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("Launch"));
	}

	@Test
	void updateProjectBadRequestPreserves400Status() throws Exception {
		when(projectService.updateProject(eq(100L), any(), eq("ada@example.com")))
				.thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due date cannot be before start date"));

		mockMvc.perform(patch("/api/v1/projects/100")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "dueDate": "2026-11-01"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Due date cannot be before start date"));
	}

	@Test
	void deleteProjectReturnsNoContent() throws Exception {
		mockMvc.perform(delete("/api/v1/projects/100")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(projectService).deleteProject(100L, "ada@example.com");
	}
}

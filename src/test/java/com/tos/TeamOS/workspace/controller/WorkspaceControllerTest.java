package com.tos.TeamOS.workspace.controller;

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
import com.tos.TeamOS.workspace.dto.WorkspaceMemberResponse;
import com.tos.TeamOS.workspace.dto.WorkspaceResponse;
import com.tos.TeamOS.workspace.model.enums.WorkspaceRole;
import com.tos.TeamOS.workspace.service.WorkspaceService;

@WebMvcTest(
		controllers = WorkspaceController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		WorkspaceControllerTest.TestSecurityConfig.class})
class WorkspaceControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private WorkspaceService workspaceService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void unauthenticatedRequestReturnsJsonUnauthorized() throws Exception {
		mockMvc.perform(get("/api/v1/workspaces"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.path").value("/api/v1/workspaces"));
	}

	@Test
	void createWorkspaceReturnsCreated() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 3, 10, 0);
		when(workspaceService.createWorkspace(any(), eq("ada@example.com")))
				.thenReturn(new WorkspaceResponse(1L, "Engineering", "Core", 10L, now, now));

		mockMvc.perform(post("/api/v1/workspaces")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Engineering",
								  "description": "Core"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(1))
				.andExpect(jsonPath("$.name").value("Engineering"));
	}

	@Test
	void getWorkspaceNotFoundPreserves404StatusInApiError() throws Exception {
		when(workspaceService.getWorkspaceById(99L, "ada@example.com"))
				.thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found"));

		mockMvc.perform(get("/api/v1/workspaces/99")
						.header("Authorization", bearerToken))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message").value("Workspace not found"))
				.andExpect(jsonPath("$.path").value("/api/v1/workspaces/99"));
	}

	@Test
	void updateWorkspaceForbiddenPreserves403Status() throws Exception {
		when(workspaceService.updateWorkspace(eq(1L), any(), eq("ada@example.com")))
				.thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Owner or admin permission required"));

		mockMvc.perform(patch("/api/v1/workspaces/1")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Updated"
								}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.message").value("Owner or admin permission required"));
	}

	@Test
	void getMembersReturnsMemberList() throws Exception {
		LocalDateTime joined = LocalDateTime.of(2026, 12, 3, 10, 0);
		when(workspaceService.getMembers(1L, "ada@example.com"))
				.thenReturn(List.of(new WorkspaceMemberResponse(
						10L, "Ada Lovelace", "ada@example.com", WorkspaceRole.OWNER, joined)));

		mockMvc.perform(get("/api/v1/workspaces/1/members")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].email").value("ada@example.com"))
				.andExpect(jsonPath("$[0].role").value("OWNER"));
	}

	@Test
	void removeMemberReturnsNoContent() throws Exception {
		mockMvc.perform(delete("/api/v1/workspaces/1/members/20")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(workspaceService).removeMember(1L, 20L, "ada@example.com");
	}

	@Test
	void transferOwnershipReturnsUpdatedWorkspace() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 10, 0);
		when(workspaceService.transferOwnership(eq(1L), any(), eq("ada@example.com")))
				.thenReturn(new WorkspaceResponse(1L, "Engineering", "Core", 20L, now, now));

		mockMvc.perform(patch("/api/v1/workspaces/1/owner")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "newOwnerUserId": 20
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ownerId").value(20));
	}

	@Test
	void transferOwnershipRejectsMissingUserId() throws Exception {
		mockMvc.perform(patch("/api/v1/workspaces/1/owner")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.details.newOwnerUserId").exists());
	}

	@Test
	void deleteWorkspaceReturnsNoContent() throws Exception {
		mockMvc.perform(delete("/api/v1/workspaces/1")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(workspaceService).deleteWorkspace(1L, "ada@example.com");
	}

	@Test
	void deleteWorkspaceForbiddenPreserves403Status() throws Exception {
		org.mockito.Mockito.doThrow(
				new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the workspace owner can delete the workspace"))
				.when(workspaceService).deleteWorkspace(1L, "ada@example.com");

		mockMvc.perform(delete("/api/v1/workspaces/1")
						.header("Authorization", bearerToken))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.message").value("Only the workspace owner can delete the workspace"));
	}
}

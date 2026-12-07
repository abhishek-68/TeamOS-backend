package com.tos.TeamOS.document.controller;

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
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.security.JwtConfiguration;
import com.tos.TeamOS.auth.security.SecurityApiExceptionHandler;
import com.tos.TeamOS.auth.security.SecurityConfiguration;
import com.tos.TeamOS.auth.service.JwtService;
import com.tos.TeamOS.document.dto.DocumentResponse;
import com.tos.TeamOS.document.dto.DocumentVersionResponse;
import com.tos.TeamOS.document.service.DocumentService;

@WebMvcTest(
		controllers = DocumentController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		DocumentControllerTest.TestSecurityConfig.class})
class DocumentControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private DocumentService documentService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void createAndSearchDocumentsWorks() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 15, 0);
		DocumentResponse doc = new DocumentResponse(
				300L, 1L, 100L, "TeamOS", 10L, "Ada Lovelace", 10L, "Ada Lovelace",
				"API Spec", "# Endpoints", "api,backend", null, null, 1, now, now);

		when(documentService.createDocument(eq(1L), any(), eq("ada@example.com"))).thenReturn(doc);
		when(documentService.searchDocuments(1L, 100L, "Spec", "ada@example.com")).thenReturn(List.of(doc));

		mockMvc.perform(post("/api/v1/workspaces/1/documents")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "API Spec",
								  "content": "# Endpoints",
								  "tags": "api,backend",
								  "projectId": 100
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(300))
				.andExpect(jsonPath("$.currentVersion").value(1));

		mockMvc.perform(get("/api/v1/workspaces/1/documents")
						.param("projectId", "100")
						.param("search", "Spec")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].title").value("API Spec"));
	}

	@Test
	void updateVersionsRestoreAndDeleteWork() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 15, 0);
		DocumentResponse v2 = new DocumentResponse(
				300L, 1L, null, null, 10L, "Ada Lovelace", 10L, "Ada Lovelace",
				"API Spec v2", "# Updated", "api", null, null, 2, now, now);

		when(documentService.updateDocument(eq(300L), any(), eq("ada@example.com"))).thenReturn(v2);
		when(documentService.getDocumentVersions(300L, "ada@example.com"))
				.thenReturn(List.of(new DocumentVersionResponse(
						2L, 300L, 2, "API Spec v2", "# Updated", "Added auth", 10L, "Ada Lovelace", now)));
		when(documentService.restoreVersion(300L, 1, "ada@example.com")).thenReturn(v2);

		mockMvc.perform(patch("/api/v1/documents/300")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "API Spec v2",
								  "content": "# Updated",
								  "changeSummary": "Added auth"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currentVersion").value(2));

		mockMvc.perform(get("/api/v1/documents/300/versions")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].versionNumber").value(2));

		mockMvc.perform(post("/api/v1/documents/300/versions/1/restore")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk());

		mockMvc.perform(delete("/api/v1/documents/300")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(documentService).deleteDocument(300L, "ada@example.com");
	}
}

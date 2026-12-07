package com.tos.TeamOS.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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

import com.tos.TeamOS.ai.dto.AiAnswerResponse;
import com.tos.TeamOS.ai.dto.MeetingSummaryResponse;
import com.tos.TeamOS.ai.dto.ProjectInsightsResponse;
import com.tos.TeamOS.ai.dto.TaskBreakdownResponse;
import com.tos.TeamOS.ai.dto.TaskSuggestionResponse;
import com.tos.TeamOS.ai.service.TeamPilotAiService;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.security.JwtConfiguration;
import com.tos.TeamOS.auth.security.SecurityApiExceptionHandler;
import com.tos.TeamOS.auth.security.SecurityConfiguration;
import com.tos.TeamOS.auth.service.JwtService;
import com.tos.TeamOS.project.model.ProjectStatus;
import com.tos.TeamOS.task.model.TaskPriority;

@WebMvcTest(
		controllers = AiAssistantController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		AiAssistantControllerTest.TestSecurityConfig.class})
class AiAssistantControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private TeamPilotAiService aiService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void analyzeProjectAndAskQuestionReturnInsights() throws Exception {
		when(aiService.analyzeProject(100L, "ada@example.com"))
				.thenReturn(new ProjectInsightsResponse(
						"local-heuristic", 100L, "TeamOS", ProjectStatus.ACTIVE,
						5, 1, 2, 1, 1, 1, 0, 20,
						"Project is 20% complete.", List.of("1 overdue task"), List.of(), List.of("Clear overdue task")));

		when(aiService.askProjectQuestion(eq(100L), any(), eq("ada@example.com")))
				.thenReturn(new AiAnswerResponse(
						"local-heuristic", "Task #1000 is overdue.", List.of(1000L), List.of("Reassign")));

		mockMvc.perform(post("/api/v1/ai/projects/100/insights")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.completionPercentage").value(20))
				.andExpect(jsonPath("$.overdueTasks").value(1));

		mockMvc.perform(post("/api/v1/ai/projects/100/ask")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "question": "What is delayed?"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.referencedTaskIds[0]").value(1000));
	}

	@Test
	void summarizeMeetingAndSuggestAndBreakdownTaskWork() throws Exception {
		when(aiService.summarizeMeeting(eq(200L), any(), eq("ada@example.com")))
				.thenReturn(new MeetingSummaryResponse(
						"local-heuristic", 200L, "Sprint Sync", "Summary", List.of("Ship v1"), List.of(), 0));
		when(aiService.suggestTask(eq(100L), any(), eq("ada@example.com")))
				.thenReturn(new TaskSuggestionResponse(
						"local-heuristic", "Fix auth bug", "Details", TaskPriority.HIGH,
						LocalDate.of(2026, 12, 12), List.of("Step 1"), "Reasoning"));
		when(aiService.breakdownTask(eq(1000L), any(), eq("ada@example.com")))
				.thenReturn(new TaskBreakdownResponse(
						"local-heuristic", 1000L, "Build AI", List.of("Step 1", "Step 2"), List.of(), "Reasoning"));

		mockMvc.perform(post("/api/v1/ai/meetings/200/summarize")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.meetingTitle").value("Sprint Sync"));

		mockMvc.perform(post("/api/v1/ai/projects/100/tasks/suggest")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "prompt": "Fix auth bug"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.recommendedPriority").value("HIGH"));

		mockMvc.perform(post("/api/v1/ai/tasks/1000/breakdown")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.suggestedSubtasks.length()").value(2));
	}
}

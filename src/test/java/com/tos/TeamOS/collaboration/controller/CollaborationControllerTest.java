package com.tos.TeamOS.collaboration.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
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
import com.tos.TeamOS.collaboration.dto.ActivityEventResponse;
import com.tos.TeamOS.collaboration.dto.ChatMessageResponse;
import com.tos.TeamOS.collaboration.dto.NotificationResponse;
import com.tos.TeamOS.collaboration.dto.UnreadCountResponse;
import com.tos.TeamOS.collaboration.model.ActivityType;
import com.tos.TeamOS.collaboration.model.ChatMessageType;
import com.tos.TeamOS.collaboration.model.NotificationType;
import com.tos.TeamOS.collaboration.service.ActivityService;
import com.tos.TeamOS.collaboration.service.ChatService;
import com.tos.TeamOS.collaboration.service.NotificationService;

@WebMvcTest(
		controllers = {ActivityController.class, NotificationController.class, ChatController.class},
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		CollaborationControllerTest.TestSecurityConfig.class})
class CollaborationControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ActivityService activityService;

	@MockitoBean
	private NotificationService notificationService;

	@MockitoBean
	private ChatService chatService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void getWorkspaceActivityReturnsFeed() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
		when(activityService.getWorkspaceActivity(10L, "ada@example.com"))
				.thenReturn(List.of(new ActivityEventResponse(
						1L, 10L, 100L, null, 2L, "Ada Lovelace",
						ActivityType.PROJECT_CREATED, "Ada created TeamOS", now)));

		mockMvc.perform(get("/api/v1/workspaces/10/activity")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].type").value("PROJECT_CREATED"))
				.andExpect(jsonPath("$[0].summary").value("Ada created TeamOS"));
	}

	@Test
	void notificationsEndpointsReturnUnreadCountAndMarkRead() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
		when(notificationService.getUnreadCount("ada@example.com"))
				.thenReturn(new UnreadCountResponse(3L));
		when(notificationService.markAsRead(9L, "ada@example.com"))
				.thenReturn(new NotificationResponse(
						9L, 2L, 3L, "Grace Hopper", 10L, 100L, 1000L,
						NotificationType.TASK_ASSIGNED, "Assigned", "Grace assigned you",
						true, now, now));

		mockMvc.perform(get("/api/v1/notifications/unread-count")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(3));

		mockMvc.perform(patch("/api/v1/notifications/9/read")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.read").value(true));
	}

	@Test
	void sendWorkspaceChatMessageReturnsCreated() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
		when(chatService.sendWorkspaceMessage(eq(10L), any(), eq("ada@example.com")))
				.thenReturn(new ChatMessageResponse(
						50L, 10L, 2L, "Ada Lovelace", null, null,
						ChatMessageType.WORKSPACE_CHAT, "Standup at 10?", now));

		mockMvc.perform(post("/api/v1/workspaces/10/chat/messages")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "content": "Standup at 10?"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(50))
				.andExpect(jsonPath("$.content").value("Standup at 10?"));
	}
}

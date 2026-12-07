package com.tos.TeamOS.meeting.controller;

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
import com.tos.TeamOS.meeting.dto.MeetingActionItemResponse;
import com.tos.TeamOS.meeting.dto.MeetingAttendeeResponse;
import com.tos.TeamOS.meeting.dto.MeetingResponse;
import com.tos.TeamOS.meeting.model.AttendeeStatus;
import com.tos.TeamOS.meeting.model.MeetingStatus;
import com.tos.TeamOS.meeting.service.MeetingService;

@WebMvcTest(
		controllers = MeetingController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, JwtService.class,
		MeetingControllerTest.TestSecurityConfig.class})
class MeetingControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private MeetingService meetingService;

	private String bearerToken;

	@BeforeEach
	void setUp() {
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hash");
		bearerToken = "Bearer " + jwtService.createToken(user).accessToken();
	}

	@Test
	void createAndListMeetingsWorks() throws Exception {
		LocalDateTime scheduled = LocalDateTime.of(2026, 12, 10, 10, 0);
		MeetingResponse response = new MeetingResponse(
				200L, 1L, null, null, 10L, "Ada Lovelace", "Architecture Sync",
				"Review Phase 4", "1. Meetings\n2. Docs", null, null,
				scheduled, 30, "https://meet.local/arch", MeetingStatus.SCHEDULED,
				List.of(), List.of(), scheduled, scheduled);

		when(meetingService.createMeeting(eq(1L), any(), eq("ada@example.com"))).thenReturn(response);
		when(meetingService.getWorkspaceMeetings(1L, null, "ada@example.com")).thenReturn(List.of(response));

		mockMvc.perform(post("/api/v1/workspaces/1/meetings")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Architecture Sync",
								  "scheduledAt": "2026-12-10T10:00:00",
								  "durationMinutes": 30
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(200))
				.andExpect(jsonPath("$.status").value("SCHEDULED"));

		mockMvc.perform(get("/api/v1/workspaces/1/meetings")
						.header("Authorization", bearerToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].title").value("Architecture Sync"));
	}

	@Test
	void rsvpAndActionItemAndDeleteMeetingWork() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 12, 7, 15, 0);
		when(meetingService.updateRsvp(eq(200L), any(), eq("ada@example.com")))
				.thenReturn(new MeetingAttendeeResponse(10L, "Ada Lovelace", "ada@example.com",
						AttendeeStatus.ACCEPTED, now));
		when(meetingService.addActionItem(eq(200L), any(), eq("ada@example.com")))
				.thenReturn(new MeetingActionItemResponse(
						700L, 200L, "Draft spec", 10L, "Ada Lovelace", null, false, now, now));

		mockMvc.perform(patch("/api/v1/meetings/200/rsvp")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "status": "ACCEPTED"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACCEPTED"));

		mockMvc.perform(post("/api/v1/meetings/200/action-items")
						.header("Authorization", bearerToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Draft spec",
								  "assigneeId": 10
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(700));

		mockMvc.perform(delete("/api/v1/meetings/200")
						.header("Authorization", bearerToken))
				.andExpect(status().isNoContent());

		verify(meetingService).deleteMeeting(200L, "ada@example.com");
	}
}

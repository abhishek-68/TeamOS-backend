package com.tos.TeamOS.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.tos.TeamOS.auth.dto.AuthResponse;
import com.tos.TeamOS.auth.exception.EmailAlreadyExistsException;
import com.tos.TeamOS.auth.exception.InvalidCredentialsException;
import com.tos.TeamOS.auth.security.JwtConfiguration;
import com.tos.TeamOS.auth.security.SecurityApiExceptionHandler;
import com.tos.TeamOS.auth.security.SecurityConfiguration;
import com.tos.TeamOS.auth.service.AuthService;

@WebMvcTest(
		controllers = AuthController.class,
		properties = {
				"jwt.secret=test-only-signing-key-with-at-least-32-bytes",
				"jwt.issuer=https://teamos.local"
		})
@Import({SecurityConfiguration.class, JwtConfiguration.class, SecurityApiExceptionHandler.class, AuthControllerTest.TestSecurityConfig.class})
class AuthControllerTest {

	@TestConfiguration
	@EnableWebSecurity
	static class TestSecurityConfig {
	}

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AuthService authService;

	@Test
	void signupReturnsCreatedAndTokenWithoutAuthHeader() throws Exception {
		when(authService.signup(any())).thenReturn(new AuthResponse("jwt-123", "Bearer", 3600));

		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Ada Lovelace",
								  "email": "ada@example.com",
								  "password": "password123"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.accessToken").value("jwt-123"))
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.expiresIn").value(3600));
	}

	@Test
	void signupValidationErrorReturnsBadRequestWithFieldDetails() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "",
								  "email": "not-an-email",
								  "password": "short"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.details.name").exists())
				.andExpect(jsonPath("$.details.email").exists())
				.andExpect(jsonPath("$.details.password").exists());
	}

	@Test
	void signupDuplicateEmailReturnsConflict() throws Exception {
		when(authService.signup(any())).thenThrow(new EmailAlreadyExistsException());

		mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name": "Ada Lovelace",
								  "email": "ada@example.com",
								  "password": "password123"
								}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409));
	}

	@Test
	void loginInvalidCredentialsReturnsUnauthorized() throws Exception {
		when(authService.login(any())).thenThrow(new InvalidCredentialsException());

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "email": "ada@example.com",
								  "password": "wrongpassword"
								}
								"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}
}

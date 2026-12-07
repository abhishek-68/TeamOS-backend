package com.tos.TeamOS.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.tos.TeamOS.auth.dto.AuthResponse;
import com.tos.TeamOS.auth.dto.LoginRequest;
import com.tos.TeamOS.auth.dto.SignupRequest;
import com.tos.TeamOS.auth.exception.EmailAlreadyExistsException;
import com.tos.TeamOS.auth.exception.InvalidCredentialsException;
import com.tos.TeamOS.auth.exception.PasswordTooLongException;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@Mock
	private JwtService jwtService;

	private AuthService authService;

	@BeforeEach
	void setUp() {
		authService = new AuthService(userRepository, passwordEncoder, jwtService);
	}

	@Test
	void signupNormalizesEmailAndReturnsToken() {
		SignupRequest request = new SignupRequest("  Ada Lovelace ", "  Ada@Example.COM ", "secret123");
		AuthResponse expected = new AuthResponse("jwt-token", "Bearer", 3600);

		when(userRepository.existsByEmail("ada@example.com")).thenReturn(false);
		when(passwordEncoder.encode("secret123")).thenReturn("hashed");
		when(userRepository.saveAndFlush(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
		when(jwtService.createToken(any(AppUser.class))).thenReturn(expected);

		AuthResponse actual = authService.signup(request);

		assertEquals(expected, actual);
		ArgumentCaptor<AppUser> userCaptor = ArgumentCaptor.forClass(AppUser.class);
		verify(userRepository).saveAndFlush(userCaptor.capture());
		assertEquals("Ada Lovelace", userCaptor.getValue().getName());
		assertEquals("ada@example.com", userCaptor.getValue().getEmail());
		assertEquals("hashed", userCaptor.getValue().getPasswordHash());
	}

	@Test
	void signupRejectsDuplicateEmail() {
		when(userRepository.existsByEmail("ada@example.com")).thenReturn(true);

		assertThrows(EmailAlreadyExistsException.class,
				() -> authService.signup(new SignupRequest("Ada", "ADA@example.com", "secret123")));
	}

	@Test
	void signupTranslatesDataIntegrityViolationToEmailAlreadyExists() {
		when(userRepository.existsByEmail("ada@example.com")).thenReturn(false);
		when(passwordEncoder.encode("secret123")).thenReturn("hashed");
		when(userRepository.saveAndFlush(any(AppUser.class))).thenThrow(new DataIntegrityViolationException("dup"));

		assertThrows(EmailAlreadyExistsException.class,
				() -> authService.signup(new SignupRequest("Ada", "ada@example.com", "secret123")));
	}

	@Test
	void signupRejectsPasswordExceeding72Utf8Bytes() {
		String longPassword = "é".repeat(37); // 74 UTF-8 bytes
		when(userRepository.existsByEmail("ada@example.com")).thenReturn(false);

		assertThrows(PasswordTooLongException.class,
				() -> authService.signup(new SignupRequest("Ada", "ada@example.com", longPassword)));
	}

	@Test
	void loginSucceedsForValidCredentials() {
		AppUser user = new AppUser("Ada", "ada@example.com", "hashed");
		AuthResponse expected = new AuthResponse("jwt-token", "Bearer", 3600);

		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
		when(passwordEncoder.matches("secret123", "hashed")).thenReturn(true);
		when(jwtService.createToken(user)).thenReturn(expected);

		AuthResponse actual = authService.login(new LoginRequest(" ADA@Example.com ", "secret123"));

		assertEquals(expected, actual);
	}

	@Test
	void loginRejectsWrongPassword() {
		AppUser user = new AppUser("Ada", "ada@example.com", "hashed");
		when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
		when(passwordEncoder.matches("wrongpass", "hashed")).thenReturn(false);

		assertThrows(InvalidCredentialsException.class,
				() -> authService.login(new LoginRequest("ada@example.com", "wrongpass")));
	}

	@Test
	void loginRejectsUnknownEmail() {
		when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

		assertThrows(InvalidCredentialsException.class,
				() -> authService.login(new LoginRequest("missing@example.com", "secret123")));
	}
}

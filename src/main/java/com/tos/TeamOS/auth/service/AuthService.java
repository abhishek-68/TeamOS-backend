package com.tos.TeamOS.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tos.TeamOS.auth.dto.AuthResponse;
import com.tos.TeamOS.auth.dto.LoginRequest;
import com.tos.TeamOS.auth.dto.SignupRequest;
import com.tos.TeamOS.auth.exception.EmailAlreadyExistsException;
import com.tos.TeamOS.auth.exception.InvalidCredentialsException;
import com.tos.TeamOS.auth.exception.PasswordTooLongException;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.repository.UserRepository;

@Service
public class AuthService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
	}

	@Transactional
	public AuthResponse signup(SignupRequest request) {
		String email = normalizeEmail(request.email());
		if (userRepository.existsByEmail(email)) {
			throw new EmailAlreadyExistsException();
		}
		validatePasswordLength(request.password());

		AppUser user = new AppUser(request.name().trim(), email, passwordEncoder.encode(request.password()));
		try {
			return jwtService.createToken(userRepository.saveAndFlush(user));
		} catch (DataIntegrityViolationException exception) {
			throw new EmailAlreadyExistsException();
		}
	}

	@Transactional(readOnly = true)
	public AuthResponse login(LoginRequest request) {
		String email = normalizeEmail(request.email());
		AppUser user = userRepository.findByEmail(email).orElseThrow(InvalidCredentialsException::new);
		validatePasswordLength(request.password());
		if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
			throw new InvalidCredentialsException();
		}
		return jwtService.createToken(user);
	}

	private String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private void validatePasswordLength(String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new PasswordTooLongException();
		}
	}
}

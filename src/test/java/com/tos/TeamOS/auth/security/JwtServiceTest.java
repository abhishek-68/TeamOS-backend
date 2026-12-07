package com.tos.TeamOS.auth.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import com.tos.TeamOS.auth.dto.AuthResponse;
import com.tos.TeamOS.auth.model.AppUser;
import com.tos.TeamOS.auth.service.JwtService;

class JwtServiceTest {

	@Test
	void createsTokenThatCanBeValidatedByConfiguredDecoder() {
		JwtConfiguration configuration = new JwtConfiguration();
		var secretKey = configuration.jwtSecretKey("test-only-signing-key-with-at-least-32-bytes");
		JwtEncoder encoder = configuration.jwtEncoder(secretKey);
		JwtDecoder decoder = configuration.jwtDecoder(secretKey, "https://teamos.local");
		JwtService jwtService = new JwtService(encoder, "https://teamos.local", Duration.ofHours(1));
		AppUser user = new AppUser("Ada Lovelace", "ada@example.com", "hashed-password");

		AuthResponse response = jwtService.createToken(user);

		var decodedToken = decoder.decode(response.accessToken());
		assertEquals("Bearer", response.tokenType());
		assertEquals(3600, response.expiresIn());
		assertEquals("ada@example.com", decodedToken.getSubject());
		assertEquals("Ada Lovelace", decodedToken.getClaimAsString("name"));
		assertEquals("https://teamos.local", decodedToken.getIssuer().toString());
	}
}

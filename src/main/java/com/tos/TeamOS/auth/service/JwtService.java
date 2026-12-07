package com.tos.TeamOS.auth.service;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.tos.TeamOS.auth.dto.AuthResponse;
import com.tos.TeamOS.auth.model.AppUser;

@Service
public class JwtService {

	private final JwtEncoder jwtEncoder;
	private final String issuer;
	private final Duration expiration;

	public JwtService(
			JwtEncoder jwtEncoder,
			@Value("${jwt.issuer}") String issuer,
			@Value("${jwt.expiration:PT1H}") Duration expiration) {
		if (expiration.isZero() || expiration.isNegative()) {
			throw new IllegalArgumentException("JWT expiration must be a positive duration");
		}
		this.jwtEncoder = jwtEncoder;
		this.issuer = issuer;
		this.expiration = expiration;
	}

	public AuthResponse createToken(AppUser user) {
		Instant issuedAt = Instant.now();
		Instant expiresAt = issuedAt.plus(expiration);
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.subject(user.getEmail())
				.claim("name", user.getName())
				.build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
		return new AuthResponse(token, "Bearer", expiration.toSeconds());
	}
}

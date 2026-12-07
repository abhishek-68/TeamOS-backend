package com.tos.TeamOS.auth.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn) {
}

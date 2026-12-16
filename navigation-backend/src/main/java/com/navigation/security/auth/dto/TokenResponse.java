package com.navigation.security.auth.dto;

/** JWT issued on successful login. */
public record TokenResponse(
    String accessToken,
    String tokenType,
    long expiresInSeconds,
    UserSummary user) {}

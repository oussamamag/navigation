package com.navigation.security.auth.dto;

import java.util.List;

/** Identity of the authenticated user returned by /auth/login and /auth/me. */
public record UserSummary(
    String username,
    String email,
    List<String> roles,
    List<String> permissions) {}

package com.navigation.identity.web;

import java.util.List;
import java.util.UUID;

public record UserResponse(
    UUID id,
    String username,
    String email,
    boolean enabled,
    List<String> roles) {}

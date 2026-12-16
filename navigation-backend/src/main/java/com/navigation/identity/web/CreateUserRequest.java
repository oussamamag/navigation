package com.navigation.identity.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateUserRequest(
    @NotBlank @Size(min = 3, max = 64) String username,
    @NotBlank @Email @Size(max = 160) String email,
    @NotBlank @Size(min = 8, max = 100) String password,
    @NotNull List<@NotBlank String> roleCodes,
    Boolean enabled) {}

package com.navigation.identity.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Updates the mutable parts of a user. Username is immutable; password has its own endpoint. */
public record UpdateUserRequest(
    @NotBlank @Email @Size(max = 160) String email,
    @NotNull List<@NotBlank String> roleCodes,
    boolean enabled) {}

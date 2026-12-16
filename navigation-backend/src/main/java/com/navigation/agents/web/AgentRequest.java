package com.navigation.agents.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AgentRequest(
    @NotBlank @Size(max = 32) String matricule,
    @NotBlank @Size(max = 80) String firstName,
    @NotBlank @Size(max = 80) String lastName,
    @Size(max = 120) String jobFunction,
    @Size(max = 120) String grade,
    @Email @Size(max = 160) String email,
    boolean active,
    String serviceCode) {}

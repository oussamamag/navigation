package com.navigation.agents.web;

import java.util.List;
import java.util.UUID;

/** Full agent view with its certifications. */
public record AgentDetailResponse(
    UUID id,
    String matricule,
    String firstName,
    String lastName,
    String jobFunction,
    String grade,
    String email,
    boolean active,
    String serviceCode,
    String serviceName,
    List<CertificationResponse> certifications) {}

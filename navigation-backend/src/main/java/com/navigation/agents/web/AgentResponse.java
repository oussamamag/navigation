package com.navigation.agents.web;

import java.util.UUID;

/** Agent list row, including a roll-up of certification health. */
public record AgentResponse(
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
    int certificationCount,
    int expiringCount,
    int expiredCount) {}

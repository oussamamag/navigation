package com.navigation.agents.web;

import com.navigation.agents.domain.ExpiryStatus;
import java.time.LocalDate;
import java.util.UUID;

/** A certification nearing or past expiry, flattened with its agent for the RH overview. */
public record ExpiringCertificationResponse(
    UUID certificationId,
    UUID agentId,
    String matricule,
    String agentName,
    String typeCode,
    String typeName,
    LocalDate expiryDate,
    ExpiryStatus status) {}

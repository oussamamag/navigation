package com.navigation.agents.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CertificationRenewalResponse(
    UUID id,
    LocalDate previousIssueDate,
    LocalDate previousExpiryDate,
    LocalDate newIssueDate,
    LocalDate newExpiryDate,
    String renewedBy,
    Instant renewedAt) {}

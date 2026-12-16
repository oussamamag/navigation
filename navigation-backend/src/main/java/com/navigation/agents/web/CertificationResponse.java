package com.navigation.agents.web;

import com.navigation.agents.domain.ExpiryStatus;
import java.time.LocalDate;
import java.util.UUID;

public record CertificationResponse(
    UUID id,
    String typeCode,
    String typeName,
    String reference,
    LocalDate issueDate,
    LocalDate expiryDate,
    ExpiryStatus status,
    String notes,
    boolean hasAttachment,
    String attachmentFileName) {}

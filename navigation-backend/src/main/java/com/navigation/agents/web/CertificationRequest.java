package com.navigation.agents.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CertificationRequest(
    @NotBlank String typeCode,
    @Size(max = 80) String reference,
    LocalDate issueDate,
    LocalDate expiryDate,
    @Size(max = 500) String notes) {}

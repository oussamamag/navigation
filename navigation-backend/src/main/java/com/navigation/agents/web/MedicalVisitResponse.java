package com.navigation.agents.web;

import com.navigation.agents.domain.MedicalVisitResult;
import java.time.LocalDate;
import java.util.UUID;

public record MedicalVisitResponse(
    UUID id,
    LocalDate visitDate,
    String examiner,
    MedicalVisitResult result,
    String restrictions,
    LocalDate nextDueDate) {}

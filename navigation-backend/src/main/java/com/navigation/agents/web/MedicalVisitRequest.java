package com.navigation.agents.web;

import com.navigation.agents.domain.MedicalVisitResult;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MedicalVisitRequest(
    @NotNull LocalDate visitDate,
    @Size(max = 160) String examiner,
    @NotNull MedicalVisitResult result,
    @Size(max = 500) String restrictions,
    LocalDate nextDueDate) {}

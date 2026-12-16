package com.navigation.agents.web;

import com.navigation.agents.domain.TrainingOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record TrainingRequest(
    @NotBlank @Size(max = 160) String title,
    @Size(max = 160) String provider,
    @NotNull LocalDate completionDate,
    @Positive Integer durationHours,
    @NotNull TrainingOutcome outcome,
    @Size(max = 80) String certificateReference) {}

package com.navigation.agents.web;

import com.navigation.agents.domain.TrainingOutcome;
import java.time.LocalDate;
import java.util.UUID;

public record TrainingResponse(
    UUID id,
    String title,
    String provider,
    LocalDate completionDate,
    Integer durationHours,
    TrainingOutcome outcome,
    String certificateReference) {}

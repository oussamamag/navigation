package com.navigation.apron.web;

import com.navigation.apron.domain.CoordinationTarget;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request DTOs for the apron coordination routing workflow (SPEC §8.2). */
public final class ApronCoordinationDtos {

  private ApronCoordinationDtos() {}

  public record RouteRequest(@NotNull CoordinationTarget target, @Size(max = 1000) String note) {}

  /** Reject a coordination request back to the sender — a reason is required. */
  public record RejectRequest(@NotBlank @Size(max = 1000) String reason) {}
}

package com.navigation.apron.web;

import com.navigation.apron.domain.CoordinationAction;
import com.navigation.apron.domain.CoordinationStatus;
import com.navigation.apron.domain.CoordinationTarget;
import com.navigation.apron.service.ApronCoordinationService;
import com.navigation.apron.web.ApronCoordinationDtos.RejectRequest;
import com.navigation.apron.web.ApronCoordinationDtos.RouteRequest;
import com.navigation.apron.web.ApronDtos.ApronLogPage;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Apron log → inter-service coordination routing (SPEC §8.2 "coordination interservices").
 * Routing an entry is a Bureau de Piste action (same gate as editing the log, {@code APRON:UPDATE}
 * — only PISTE holds it today). Acknowledging / resolving / rejecting is restricted to the service
 * the entry was actually routed to: {@code APRON:COORDINATE} is the coarse-grained "I can
 * participate in coordination" gate, and {@code apronCoordinationAuthz.canAct} is the row-level
 * check that the caller's role is the one this specific entry was routed to (an ADMIN override is
 * still available via {@code APRON:ADMIN}, same convention as every other module here).
 */
@Tag(name = "Bureau de Piste — Coordination")
@RestController
@RequestMapping("/api/v1/apron")
@RequiredArgsConstructor
public class ApronCoordinationController {

  private static final String ACT_GUARD =
      "hasPermission('APRON','ADMIN')"
          + " or (hasPermission('APRON','COORDINATE') and @apronCoordinationAuthz.canAct(#id, authentication))";

  private final ApronCoordinationService coordination;

  @Operation(summary = "Route an apron log entry to another service for coordination")
  @PostMapping("/log/{id}/coordination/route")
  @PreAuthorize("hasPermission('APRON','UPDATE')")
  public ApronLogResponse route(
      @PathVariable UUID id, @Valid @RequestBody RouteRequest request, Authentication auth) {
    return coordination.route(id, request.target(), request.note(), auth.getName());
  }

  @Operation(summary = "Acknowledge a coordination request routed to my service")
  @PostMapping("/log/{id}/coordination/acknowledge")
  @PreAuthorize(ACT_GUARD)
  public ApronLogResponse acknowledge(@PathVariable UUID id, Authentication auth) {
    return coordination.transition(id, CoordinationAction.ACKNOWLEDGE, null, auth.getName());
  }

  @Operation(summary = "Resolve a coordination request routed to my service")
  @PostMapping("/log/{id}/coordination/resolve")
  @PreAuthorize(ACT_GUARD)
  public ApronLogResponse resolve(@PathVariable UUID id, Authentication auth) {
    return coordination.transition(id, CoordinationAction.RESOLVE, null, auth.getName());
  }

  @Operation(summary = "Reject a coordination request back to the sender — reason required")
  @PostMapping("/log/{id}/coordination/reject")
  @PreAuthorize(ACT_GUARD)
  public ApronLogResponse reject(
      @PathVariable UUID id, @Valid @RequestBody RejectRequest request, Authentication auth) {
    return coordination.transition(id, CoordinationAction.REJECT, request.reason(), auth.getName());
  }

  @Operation(summary = "My coordination inbox: apron log entries routed to a service I hold a role for")
  @GetMapping("/coordination/inbox")
  @PreAuthorize("hasPermission('APRON','COORDINATE')")
  public ApronLogPage inbox(
      @RequestParam(required = false) CoordinationStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size,
      Authentication auth) {
    return coordination.inbox(callerTargets(auth), status, page, Math.min(size, 200));
  }

  /** The {@link CoordinationTarget} services the caller holds a role for (usually zero or one). */
  private static Set<CoordinationTarget> callerTargets(Authentication auth) {
    Set<CoordinationTarget> targets = EnumSet.noneOf(CoordinationTarget.class);
    for (GrantedAuthority ga : auth.getAuthorities()) {
      String a = ga.getAuthority();
      if (!a.startsWith("ROLE_")) {
        continue;
      }
      try {
        targets.add(CoordinationTarget.valueOf(a.substring("ROLE_".length())));
      } catch (IllegalArgumentException ignored) {
        // Not a coordination-target role (e.g. ROLE_PISTE, ROLE_ADMIN) — not an inbox owner.
      }
    }
    return targets;
  }
}

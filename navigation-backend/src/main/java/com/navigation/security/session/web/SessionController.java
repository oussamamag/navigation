package com.navigation.security.session.web;

import com.navigation.security.jwt.JwtAuthenticationFilter;
import com.navigation.security.session.SessionService;
import com.navigation.security.session.web.SessionDtos.SessionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service session management (SPEC §9.1): list and revoke one's own active login sessions.
 * Self-service, not RBAC-matrix-gated — same {@code isAuthenticated()} convention as
 * {@code UserController#changeOwnPassword}: any authenticated user manages their own sessions,
 * never someone else's (ownership is enforced in {@link SessionService}, not by the caller
 * supplying a user id).
 */
@Tag(name = "Sessions")
@RestController
@RequestMapping("/api/v1/users/me/sessions")
@RequiredArgsConstructor
public class SessionController {

  private final SessionService sessionService;

  @Operation(summary = "List my active login sessions")
  @GetMapping
  @PreAuthorize("isAuthenticated()")
  public List<SessionResponse> list(Principal principal, HttpServletRequest request) {
    return sessionService.listActive(principal.getName(), currentSessionId(request));
  }

  @Operation(summary = "Revoke one of my sessions (forces re-login on that device)")
  @DeleteMapping("/{id}")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revoke(Principal principal, @PathVariable UUID id) {
    sessionService.revoke(principal.getName(), id);
  }

  @Operation(summary = "Revoke all my other sessions (keeps the one making this request)")
  @DeleteMapping
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revokeAllOthers(Principal principal, HttpServletRequest request) {
    sessionService.revokeAllExceptCurrent(principal.getName(), currentSessionId(request));
  }

  private static UUID currentSessionId(HttpServletRequest request) {
    Object sid = request.getAttribute(JwtAuthenticationFilter.SESSION_ID_ATTRIBUTE);
    return sid == null ? null : UUID.fromString((String) sid);
  }
}

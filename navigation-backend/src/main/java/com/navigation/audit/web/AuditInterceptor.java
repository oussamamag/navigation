package com.navigation.audit.web;

import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.AuditService;
import com.navigation.audit.service.FieldChange;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Auto-audits every mutating API request (POST/PUT/PATCH/DELETE) once the request completes, so
 * all modules are covered without per-controller code. Runs inside the security context, so the
 * authenticated actor is available. Login is audited separately (actor known only after auth).
 *
 * <p>Also drains any before/after field diff a service staged on {@link AuditChangeTracker} during
 * the request (SPEC §9.4) and hands it to {@link AuditService#record} so it is persisted linked to
 * this audit row. The drain happens unconditionally — even on the early-return paths below — so a
 * pooled worker thread never carries stale diff state into the next request it serves.
 */
@Component
@RequiredArgsConstructor
public class AuditInterceptor implements HandlerInterceptor {

  private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");
  private final AuditService auditService;
  private final AuditChangeTracker changeTracker;

  @Override
  public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
      @Nullable Object handler, @Nullable Exception ex) {
    String method = request.getMethod();
    String path = request.getRequestURI();
    if (!MUTATING.contains(method) || !path.startsWith("/api/")) {
      changeTracker.drainAndClear();
      return;
    }
    if (path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/mfa/verify")) {
      changeTracker.drainAndClear(); // audited with the resolved username in AuthService (recordLogin)
      return;
    }
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    String actor = auth == null ? null : auth.getName();
    List<FieldChange> changes = changeTracker.drainAndClear();
    auditService.record(actor, actionFor(method), method, path, response.getStatus(),
        AuditService.clientIp(request), changes);
  }

  private static String actionFor(String method) {
    return switch (method) {
      case "POST" -> "CREATE";
      case "PUT", "PATCH" -> "UPDATE";
      case "DELETE" -> "DELETE";
      default -> "ACTION";
    };
  }
}

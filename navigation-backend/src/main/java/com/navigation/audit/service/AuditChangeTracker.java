package com.navigation.audit.service;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Carries a before/after field diff, computed by a service method, across to the
 * {@code AuditInterceptor} that writes the actual {@code audit_logs} row after the controller
 * method returns (SPEC §9.4).
 *
 * <p>The interceptor runs purely at the HTTP layer ({@code HandlerInterceptor#afterCompletion}):
 * it has no access to JPA entity state, before or after. Before/after values genuinely only exist
 * at the service layer, where the entity is loaded and mutated. This component bridges the two
 * without changing the interceptor's job: a service that wants a diff recorded calls {@link
 * #stage(List)} once it knows the update succeeded; the interceptor, running later in the same
 * request thread (synchronous Spring MVC, no thread handoff), drains it via {@link #drainAndClear}
 * and hands it to {@code AuditService#record} to persist alongside the audit log row.
 *
 * <p>Backed by a {@link ThreadLocal} rather than a request attribute for simplicity, since both
 * sides run on the same servlet-container worker thread. {@link #drainAndClear} always clears the
 * slot — even when nothing was staged — so a pooled worker thread never leaks state into the next,
 * unrelated request it serves.
 */
@Component
public class AuditChangeTracker {

  private final ThreadLocal<List<FieldChange>> pending = new ThreadLocal<>();

  /** Appends {@code changes} to whatever is already staged for the current request thread. */
  public void stage(List<FieldChange> changes) {
    if (changes == null || changes.isEmpty()) {
      return;
    }
    List<FieldChange> existing = pending.get();
    if (existing == null) {
      pending.set(new ArrayList<>(changes));
    } else {
      existing.addAll(changes);
    }
  }

  /** Returns whatever was staged for this request thread, then clears the slot unconditionally. */
  public List<FieldChange> drainAndClear() {
    List<FieldChange> changes = pending.get();
    pending.remove();
    return changes == null ? List.of() : changes;
  }
}

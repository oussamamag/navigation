package com.navigation.security.rbac;

import com.navigation.apron.domain.ApronLog;
import com.navigation.apron.domain.CoordinationTarget;
import com.navigation.apron.repository.ApronLogRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Data-driven authorization helper referenced from {@code @PreAuthorize} on the apron
 * coordination endpoints (SPEC §8.2 "coordination interservices"). Acknowledging, resolving or
 * rejecting a routed apron log entry is restricted to the service it was actually routed to — not
 * to anyone holding a general apron permission — so (like {@link DocValidationAuthorizer}'s
 * per-document delegation check) this is evaluated here, against the row, rather than as a static
 * authority check:
 *
 * <pre>{@code @PreAuthorize("hasPermission('APRON','ADMIN')
 *     or (hasPermission('APRON','COORDINATE') and @apronCoordinationAuthz.canAct(#id, authentication))")}</pre>
 *
 * <p>A caller "is" the routed-to service when their authorities contain the role authority
 * {@code ROLE_<target>} (every user carries one such authority per role they hold — see
 * {@code NavigationUserDetailsService}).
 */
@Component("apronCoordinationAuthz")
@RequiredArgsConstructor
public class ApronCoordinationAuthorizer {

  private final ApronLogRepository logs;

  /** True when {@code auth} holds the role the log entry identified by {@code logId} was routed to. */
  public boolean canAct(UUID logId, Authentication auth) {
    if (auth == null || logId == null || !auth.isAuthenticated()) {
      return false;
    }
    CoordinationTarget target = logs.findById(logId)
        .map(ApronLog::getCoordinationTarget)
        .orElse(null);
    if (target == null) {
      return false;
    }
    String required = "ROLE_" + target.name();
    for (GrantedAuthority ga : auth.getAuthorities()) {
      if (ga.getAuthority().equals(required)) {
        return true;
      }
    }
    return false;
  }
}

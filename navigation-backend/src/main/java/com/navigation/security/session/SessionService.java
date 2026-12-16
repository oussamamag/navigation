package com.navigation.security.session;

import com.navigation.audit.service.AuditService;
import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.session.domain.UserSession;
import com.navigation.security.session.repository.UserSessionRepository;
import com.navigation.security.session.web.SessionDtos.SessionResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Session tracking alongside the stateless JWT (SPEC §9.1). A row is created on every successful
 * login (local, LDAP, or post-MFA); its id is embedded as the JWT's {@code sid} claim. Revoking a
 * row here takes effect on the very next request carrying that JWT — see
 * {@code JwtAuthenticationFilter} — without needing a token blocklist or shortening JWT expiry.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

  /** Avoid writing last_seen_at on every single request; refresh at most this often. */
  private static final Duration TOUCH_THROTTLE = Duration.ofSeconds(30);

  private final UserSessionRepository sessions;
  private final UserRepository users;

  @Transactional
  public UserSession create(User user, Duration ttl) {
    HttpServletRequest request = currentRequest();
    String userAgent = request == null ? null : request.getHeader("User-Agent");

    UserSession session = new UserSession();
    session.setUser(user);
    session.setIp(request == null ? null : AuditService.clientIp(request));
    session.setUserAgent(truncate(userAgent, 255));
    session.setDeviceLabel(deviceLabel(userAgent));
    Instant now = Instant.now();
    session.setLastSeenAt(now);
    session.setExpiresAt(now.plus(ttl));
    return sessions.save(session);
  }

  /**
   * Called by {@code JwtAuthenticationFilter} on every authenticated request: is the session still
   * active, and if so record its activity.
   *
   * <p>The activity timestamp is written with a single atomic UPDATE, throttled to once per
   * {@link #TOUCH_THROTTLE}. It used to be a read-modify-write of the entity: two simultaneous
   * requests of the same session (e.g. a page loading two things at once) then collided on the
   * optimistic version and one of them failed. Recording activity is best effort — it must never
   * reject a request whose session is valid.
   */
  @Transactional
  public boolean touchIfActive(UUID sessionId) {
    Instant now = Instant.now();
    boolean active = sessions.findById(sessionId).filter(s -> s.isActive(now)).isPresent();
    if (active) {
      try {
        sessions.touch(sessionId, now, now.minus(TOUCH_THROTTLE));
      } catch (RuntimeException e) {
        log.debug("Activité de session non enregistrée ({}) : {}", sessionId, e.getMessage());
      }
    }
    return active;
  }

  @Transactional(readOnly = true)
  public List<SessionResponse> listActive(String username, UUID currentSessionId) {
    return listActive(requireUser(username), currentSessionId);
  }

  @Transactional(readOnly = true)
  public List<SessionResponse> listActive(User user, UUID currentSessionId) {
    Instant now = Instant.now();
    return sessions
        .findByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastSeenAtDesc(user.getId(), now)
        .stream()
        .map(s -> new SessionResponse(
            s.getId(), s.getDeviceLabel(), s.getIp(), s.getCreatedAt(), s.getLastSeenAt(),
            s.getExpiresAt(), s.getId().equals(currentSessionId)))
        .toList();
  }

  /** Revoke one session — must belong to {@code user} (404, not 403, to avoid leaking existence). */
  @Transactional
  public void revoke(User user, UUID sessionId) {
    UserSession session = sessions.findById(sessionId)
        .filter(s -> s.getUser().getId().equals(user.getId()))
        .orElseThrow(() -> new NotFoundException("Session not found: " + sessionId));
    session.setRevokedAt(Instant.now());
  }

  @Transactional
  public void revoke(String username, UUID sessionId) {
    revoke(requireUser(username), sessionId);
  }

  /** "Log out other devices": revokes every other active session, keeping {@code keepSessionId}. */
  @Transactional
  public int revokeAllExceptCurrent(User user, UUID keepSessionId) {
    Instant now = Instant.now();
    return keepSessionId == null
        ? sessions.revokeAllForUser(user.getId(), now)
        : sessions.revokeAllForUserExcept(user.getId(), keepSessionId, now);
  }

  @Transactional
  public int revokeAllExceptCurrent(String username, UUID keepSessionId) {
    return revokeAllExceptCurrent(requireUser(username), keepSessionId);
  }

  private User requireUser(String username) {
    return users.findByUsername(username)
        .orElseThrow(() -> new NotFoundException("User not found: " + username));
  }

  private static HttpServletRequest currentRequest() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
      return attrs.getRequest();
    }
    return null;
  }

  private static String truncate(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max);
  }

  /** Coarse, dependency-free device/browser label — good enough for a "which device is this" list. */
  private static String deviceLabel(String userAgent) {
    if (userAgent == null || userAgent.isBlank()) {
      return "Appareil inconnu";
    }
    String ua = userAgent.toLowerCase();
    String os;
    if (ua.contains("windows")) {
      os = "Windows";
    } else if (ua.contains("iphone") || ua.contains("ipad")) {
      os = "iOS";
    } else if (ua.contains("android")) {
      os = "Android";
    } else if (ua.contains("mac os")) {
      os = "macOS";
    } else if (ua.contains("linux")) {
      os = "Linux";
    } else {
      os = "Appareil";
    }
    String browser;
    if (ua.contains("edg/")) {
      browser = "Edge";
    } else if (ua.contains("chrome/") && !ua.contains("chromium")) {
      browser = "Chrome";
    } else if (ua.contains("firefox/")) {
      browser = "Firefox";
    } else if (ua.contains("safari/") && !ua.contains("chrome")) {
      browser = "Safari";
    } else {
      browser = "navigateur";
    }
    return os + " — " + browser;
  }
}

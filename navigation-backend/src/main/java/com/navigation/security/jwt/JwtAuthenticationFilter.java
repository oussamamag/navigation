package com.navigation.security.jwt;

import com.navigation.security.session.SessionService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads a Bearer token, validates it, and populates the {@link SecurityContextHolder} with the
 * subject and {@code MODULE:ACTION} authorities. Invalid/missing tokens simply leave the request
 * anonymous — the security chain then rejects protected endpoints with 401.
 *
 * <p>Two additional checks for SPEC §9.1 (MFA / session management), both of which also just leave
 * the request anonymous rather than authenticating it:
 * <ul>
 *   <li>A token whose only purpose is the "password accepted, TOTP code pending" MFA challenge
 *       ({@code purpose=mfa-pending}, see {@code JwtService#generateMfaChallengeToken}) is never
 *       accepted as a bearer credential, even though it is validly signed.</li>
 *   <li>A token carrying a {@code sid} claim is only honoured while that session is still active
 *       in {@link SessionService} — revoking a session (SPEC §9.1) therefore takes effect on the
 *       very next request, without waiting for the JWT to expire.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  /** Request attribute the current request's session id is exposed under, once validated. */
  public static final String SESSION_ID_ATTRIBUTE = "navigation.sessionId";

  private final JwtService jwtService;
  private final SessionService sessionService;

  @Override
  protected void doFilterInternal(@NonNull HttpServletRequest request,
                                  @NonNull HttpServletResponse response,
                                  @NonNull FilterChain chain) throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header != null && header.startsWith("Bearer ")) {
      String token = header.substring(7);
      try {
        Claims claims = jwtService.parse(token);
        if (jwtService.isMfaChallenge(claims)) {
          SecurityContextHolder.clearContext();
          chain.doFilter(request, response);
          return;
        }
        String sid = claims.get("sid", String.class);
        if (sid != null && !sessionService.touchIfActive(UUID.fromString(sid))) {
          // Session was revoked (or expired) — reject even though the JWT itself is still valid.
          SecurityContextHolder.clearContext();
          chain.doFilter(request, response);
          return;
        }
        @SuppressWarnings("unchecked")
        List<String> authorities = (List<String>) claims.getOrDefault("authorities", List.of());
        var granted = authorities.stream()
            .filter(Objects::nonNull)
            .map(SimpleGrantedAuthority::new)
            .toList();
        var authentication =
            new UsernamePasswordAuthenticationToken(claims.getSubject(), null, granted);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        if (sid != null) {
          request.setAttribute(SESSION_ID_ATTRIBUTE, sid);
        }
      } catch (JwtException | IllegalArgumentException ex) {
        SecurityContextHolder.clearContext();
      }
    }
    chain.doFilter(request, response);
  }
}

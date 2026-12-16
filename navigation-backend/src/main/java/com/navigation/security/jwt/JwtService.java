package com.navigation.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues and validates HS256 JWTs. Authorities are carried as an {@code authorities} claim of the
 * form {@code MODULE:ACTION} (see {@link com.navigation.security.rbac.NavigationPermissionEvaluator}).
 * Phase 1B replaces the demo issuance with real credential + permission resolution.
 *
 * <p>Two other token shapes added for SPEC §9.1 (MFA / session management):
 * <ul>
 *   <li>A full access token may also carry a {@code sid} claim (the session id created at login)
 *       — {@code JwtAuthenticationFilter} uses it to reject requests on a revoked session.</li>
 *   <li>{@link #generateMfaChallengeToken} issues a short-lived, authority-less token whose only
 *       purpose is to prove "password already verified" between the two steps of an MFA login. It
 *       carries {@code purpose=mfa-pending} precisely so it can never be mistaken for a real
 *       bearer token — {@code JwtAuthenticationFilter} explicitly refuses to authenticate with it.</li>
 * </ul>
 */
@Service
public class JwtService {

  private static final String MFA_PENDING_PURPOSE = "mfa-pending";

  private final SecretKey key;
  private final long expirySeconds;
  private final String issuer;
  private final long mfaChallengeExpirySeconds;

  public JwtService(
      @Value("${navigation.security.jwt.secret}") String secret,
      @Value("${navigation.security.jwt.expiry-seconds:3600}") long expirySeconds,
      @Value("${navigation.security.jwt.issuer:navigation}") String issuer,
      @Value("${navigation.security.jwt.mfa-challenge-expiry-seconds:300}") long mfaChallengeExpirySeconds) {
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.expirySeconds = expirySeconds;
    this.issuer = issuer;
    this.mfaChallengeExpirySeconds = mfaChallengeExpirySeconds;
  }

  /** Full access token, no session tracking (kept for callers that don't track sessions). */
  public String generateToken(String subject, List<String> authorities) {
    return generateToken(subject, authorities, null);
  }

  /** Full access token carrying the session id, so a later revocation can be enforced. */
  public String generateToken(String subject, List<String> authorities, UUID sessionId) {
    Instant now = Instant.now();
    var builder = Jwts.builder()
        .subject(subject)
        .issuer(issuer)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(expirySeconds)))
        .claim("authorities", authorities);
    if (sessionId != null) {
      builder.claim("sid", sessionId.toString());
    }
    return builder.signWith(key).compact();
  }

  /**
   * Short-lived token proving the password step of an MFA login succeeded. Carries no
   * authorities and is never accepted as a bearer token by {@code JwtAuthenticationFilter}.
   */
  public String generateMfaChallengeToken(String subject) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(subject)
        .issuer(issuer)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(mfaChallengeExpirySeconds)))
        .claim("purpose", MFA_PENDING_PURPOSE)
        .signWith(key)
        .compact();
  }

  public boolean isMfaChallenge(Claims claims) {
    return MFA_PENDING_PURPOSE.equals(claims.get("purpose"));
  }

  public Claims parse(String token) {
    return Jwts.parser()
        .verifyWith(key)
        .requireIssuer(issuer)
        .build()
        .parseSignedClaims(token)
        .getPayload();
  }

  public long getExpirySeconds() {
    return expirySeconds;
  }

  public long getMfaChallengeExpirySeconds() {
    return mfaChallengeExpirySeconds;
  }
}

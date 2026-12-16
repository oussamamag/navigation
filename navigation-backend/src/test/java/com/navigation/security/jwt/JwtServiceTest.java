package com.navigation.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Pure unit test — no Spring context / DB required, so it keeps {@code mvn verify} fast & offline. */
class JwtServiceTest {

  private final JwtService jwtService =
      new JwtService("unit-test-secret-that-is-long-enough-32bytes+", 3600, "navigation", 300);

  @Test
  void generatesAndParsesTokenWithAuthorities() {
    String token = jwtService.generateToken("alice", List.of("AGENTS:READ", "AGENTS:CREATE"));

    Claims claims = jwtService.parse(token);

    assertThat(claims.getSubject()).isEqualTo("alice");
    assertThat(claims.getIssuer()).isEqualTo("navigation");
    assertThat(claims.get("authorities", List.class))
        .containsExactly("AGENTS:READ", "AGENTS:CREATE");
    assertThat(claims.get("sid")).isNull();
    assertThat(jwtService.isMfaChallenge(claims)).isFalse();
  }

  @Test
  void generatesAndParsesTokenWithSessionId() {
    UUID sessionId = UUID.randomUUID();
    String token = jwtService.generateToken("alice", List.of("AGENTS:READ"), sessionId);

    Claims claims = jwtService.parse(token);

    assertThat(claims.get("sid", String.class)).isEqualTo(sessionId.toString());
  }

  @Test
  void mfaChallengeTokenCarriesNoAuthoritiesAndIsFlagged() {
    String token = jwtService.generateMfaChallengeToken("alice");

    Claims claims = jwtService.parse(token);

    assertThat(claims.getSubject()).isEqualTo("alice");
    assertThat(claims.get("authorities")).isNull();
    assertThat(jwtService.isMfaChallenge(claims)).isTrue();
  }

  @Test
  void rejectsTokenSignedWithADifferentKey() {
    JwtService other =
        new JwtService("a-totally-different-secret-key-32bytes-min!", 3600, "navigation", 300);
    String foreign = other.generateToken("mallory", List.of("ADMIN:ADMIN"));

    assertThatThrownBy(() -> jwtService.parse(foreign)).isInstanceOf(JwtException.class);
  }
}

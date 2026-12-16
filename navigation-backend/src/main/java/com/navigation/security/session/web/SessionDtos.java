package com.navigation.security.session.web;

import java.time.Instant;
import java.util.UUID;

public final class SessionDtos {

  private SessionDtos() {}

  /** One active login session, as surfaced to the owning user (SPEC §9.1 session management). */
  public record SessionResponse(
      UUID id,
      String deviceLabel,
      String ip,
      Instant createdAt,
      Instant lastSeenAt,
      Instant expiresAt,
      boolean current) {}
}

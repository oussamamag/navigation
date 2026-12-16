package com.navigation.security.session.repository;

import com.navigation.security.session.domain.UserSession;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

  List<UserSession> findByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastSeenAtDesc(
      UUID userId, Instant now);

  @Modifying
  @Query("update UserSession s set s.revokedAt = :now "
      + "where s.user.id = :userId and s.revokedAt is null and s.id <> :exceptId")
  int revokeAllForUserExcept(@Param("userId") UUID userId, @Param("exceptId") UUID exceptId,
      @Param("now") Instant now);

  @Modifying
  @Query("update UserSession s set s.revokedAt = :now "
      + "where s.user.id = :userId and s.revokedAt is null")
  int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);

  /**
   * Records activity with one atomic UPDATE (no read-modify-write, no optimistic version check):
   * concurrent requests of the same session can no longer collide on the session row.
   */
  @Modifying
  @Query("update UserSession s set s.lastSeenAt = :now where s.id = :id and s.lastSeenAt < :before")
  int touch(@Param("id") UUID id, @Param("now") Instant now, @Param("before") Instant before);
}

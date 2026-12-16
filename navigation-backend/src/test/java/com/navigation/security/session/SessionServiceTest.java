package com.navigation.security.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.session.domain.UserSession;
import com.navigation.security.session.repository.UserSessionRepository;
import com.navigation.security.session.web.SessionDtos.SessionResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Session tracking alongside the stateless JWT (SPEC §9.1): create at login, list, and revoke
 * one or all other sessions, with ownership enforced (a session never leaks to, or is revocable
 * by, a different account).
 */
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

  @Mock private UserSessionRepository sessions;
  @Mock private UserRepository users;

  private SessionService sessionService;

  @BeforeEach
  void setUp() {
    sessionService = new SessionService(sessions, users);
  }

  private static User user(String username) {
    User user = new User();
    user.setUsername(username);
    user.setId(UUID.randomUUID());
    return user;
  }

  private static UserSession session(User owner, boolean revoked, Instant expiresAt) {
    UserSession session = new UserSession();
    session.setId(UUID.randomUUID());
    session.setUser(owner);
    session.setLastSeenAt(Instant.now());
    session.setExpiresAt(expiresAt);
    if (revoked) {
      session.setRevokedAt(Instant.now());
    }
    return session;
  }

  @Test
  void createPersistsASessionExpiringAfterTheGivenTtl() {
    User user = user("alice");
    when(sessions.save(org.mockito.ArgumentMatchers.any(UserSession.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    UserSession created = sessionService.create(user, Duration.ofMinutes(5));

    assertThat(created.getUser()).isEqualTo(user);
    assertThat(created.getExpiresAt()).isAfter(Instant.now());
    assertThat(created.getLastSeenAt()).isNotNull();
  }

  @Test
  void touchIfActiveReturnsFalseForARevokedSession() {
    User user = user("alice");
    UserSession revoked = session(user, true, Instant.now().plusSeconds(60));
    when(sessions.findById(revoked.getId())).thenReturn(Optional.of(revoked));

    assertThat(sessionService.touchIfActive(revoked.getId())).isFalse();
  }

  @Test
  void touchIfActiveReturnsFalseForAnExpiredSession() {
    User user = user("alice");
    UserSession expired = session(user, false, Instant.now().minusSeconds(1));
    when(sessions.findById(expired.getId())).thenReturn(Optional.of(expired));

    assertThat(sessionService.touchIfActive(expired.getId())).isFalse();
  }

  @Test
  void touchIfActiveReturnsFalseForAnUnknownSession() {
    UUID unknown = UUID.randomUUID();
    when(sessions.findById(unknown)).thenReturn(Optional.empty());

    assertThat(sessionService.touchIfActive(unknown)).isFalse();
  }

  @Test
  void touchIfActiveReturnsTrueForAnActiveSession() {
    User user = user("alice");
    UserSession active = session(user, false, Instant.now().plusSeconds(3600));
    when(sessions.findById(active.getId())).thenReturn(Optional.of(active));

    assertThat(sessionService.touchIfActive(active.getId())).isTrue();
    // Activité enregistrée par une mise à jour atomique (plus de conflit de version).
    org.mockito.Mockito.verify(sessions).touch(
        org.mockito.ArgumentMatchers.eq(active.getId()), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any());
  }

  @Test
  void aFailedActivityUpdateNeverRejectsAValidSession() {
    // Deux requêtes simultanées de la même session : l'enregistrement de l'activité peut échouer,
    // la requête doit quand même passer.
    User user = user("alice");
    UserSession active = session(user, false, Instant.now().plusSeconds(3600));
    when(sessions.findById(active.getId())).thenReturn(Optional.of(active));
    when(sessions.touch(org.mockito.ArgumentMatchers.eq(active.getId()),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
        .thenThrow(new org.springframework.dao.PessimisticLockingFailureException("conflit"));

    assertThat(sessionService.touchIfActive(active.getId())).isTrue();
  }

  @Test
  void listActiveFlagsTheCurrentSession() {
    User user = user("alice");
    UserSession a = session(user, false, Instant.now().plusSeconds(3600));
    UserSession b = session(user, false, Instant.now().plusSeconds(3600));
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    when(sessions.findByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastSeenAtDesc(
        org.mockito.ArgumentMatchers.eq(user.getId()), org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of(a, b));

    List<SessionResponse> result = sessionService.listActive("alice", a.getId());

    assertThat(result).hasSize(2);
    assertThat(result.stream().filter(SessionResponse::current).map(SessionResponse::id))
        .containsExactly(a.getId());
  }

  @Test
  void revokeRefusesToTouchAnotherUsersSession() {
    User alice = user("alice");
    User bob = user("bob");
    UserSession bobsSession = session(bob, false, Instant.now().plusSeconds(3600));
    when(users.findByUsername("alice")).thenReturn(Optional.of(alice));
    when(sessions.findById(bobsSession.getId())).thenReturn(Optional.of(bobsSession));

    org.assertj.core.api.Assertions
        .assertThatThrownBy(() -> sessionService.revoke("alice", bobsSession.getId()))
        .isInstanceOf(NotFoundException.class);
    assertThat(bobsSession.getRevokedAt()).isNull();
  }

  @Test
  void revokeMarksOwnSessionAsRevoked() {
    User alice = user("alice");
    UserSession mine = session(alice, false, Instant.now().plusSeconds(3600));
    when(users.findByUsername("alice")).thenReturn(Optional.of(alice));
    when(sessions.findById(mine.getId())).thenReturn(Optional.of(mine));

    sessionService.revoke("alice", mine.getId());

    assertThat(mine.getRevokedAt()).isNotNull();
  }

  @Test
  void revokeAllExceptCurrentKeepsTheCallingSession() {
    User alice = user("alice");
    UUID keep = UUID.randomUUID();
    when(users.findByUsername("alice")).thenReturn(Optional.of(alice));

    sessionService.revokeAllExceptCurrent("alice", keep);

    verify(sessions).revokeAllForUserExcept(
        org.mockito.ArgumentMatchers.eq(alice.getId()), org.mockito.ArgumentMatchers.eq(keep),
        org.mockito.ArgumentMatchers.any());
  }

  @Test
  void revokeAllExceptCurrentRevokesEverythingWhenNoCurrentSessionIsKnown() {
    User alice = user("alice");
    when(users.findByUsername("alice")).thenReturn(Optional.of(alice));

    sessionService.revokeAllExceptCurrent("alice", null);

    verify(sessions).revokeAllForUser(
        org.mockito.ArgumentMatchers.eq(alice.getId()), org.mockito.ArgumentMatchers.any());
  }
}

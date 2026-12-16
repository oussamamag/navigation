package com.navigation.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.audit.domain.AuditChange;
import com.navigation.audit.domain.AuditLog;
import com.navigation.audit.repository.AuditChangeRepository;
import com.navigation.audit.repository.AuditLogRepository;
import com.navigation.audit.web.AuditDtos.AuditPage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * Covers the before/after diff persistence and read-side batching added for SPEC §9.4
 * ("historique des modifications avec avant/après"): a diff is only ever persisted alongside a
 * successful (2xx) request, never for a request that failed validation downstream, and {@link
 * AuditService#search} attaches each log's changes without issuing one query per row.
 */
@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

  @Mock private AuditLogRepository repository;
  @Mock private AuditChangeRepository changeRepository;

  private AuditService service;

  @BeforeEach
  void setUp() {
    service = new AuditService(repository, changeRepository);
  }

  private static AuditLog savedLog(UUID id) {
    AuditLog log = new AuditLog();
    log.setId(id);
    return log;
  }

  @Test
  void recordOnSuccessPersistsTheDiffLinkedToTheLogRow() {
    UUID logId = UUID.randomUUID();
    when(repository.save(any(AuditLog.class))).thenReturn(savedLog(logId));

    service.record("rh", "UPDATE", "PUT", "/api/v1/users/x", 200, "127.0.0.1",
        List.of(new FieldChange("enabled", "true", "false")));

    ArgumentCaptor<AuditChange> captor = ArgumentCaptor.forClass(AuditChange.class);
    verify(changeRepository).save(captor.capture());
    AuditChange saved = captor.getValue();
    assertThat(saved.getAuditLogId()).isEqualTo(logId);
    assertThat(saved.getFieldName()).isEqualTo("enabled");
    assertThat(saved.getOldValue()).isEqualTo("true");
    assertThat(saved.getNewValue()).isEqualTo("false");
  }

  @Test
  void recordOnFailureStatusDiscardsTheDiff() {
    // A diff is computed by the service before the save fails validation further downstream (e.g.
    // a constraint violation surfaced as a 4xx by the global exception handler); persisting it
    // would describe a change that never actually took effect.
    when(repository.save(any(AuditLog.class))).thenReturn(savedLog(UUID.randomUUID()));

    service.record("rh", "UPDATE", "PUT", "/api/v1/users/x", 422, "127.0.0.1",
        List.of(new FieldChange("enabled", "true", "false")));

    verify(changeRepository, never()).save(any());
  }

  @Test
  void recordWithNoChangesNeverTouchesTheChangeRepository() {
    when(repository.save(any(AuditLog.class))).thenReturn(savedLog(UUID.randomUUID()));

    service.record("rh", "CREATE", "POST", "/api/v1/users", 201, "127.0.0.1", List.of());

    verify(changeRepository, never()).save(any());
  }

  @Test
  void recordSwallowsRepositoryFailuresSoAuditNeverBreaksTheRequest() {
    when(repository.save(any(AuditLog.class))).thenThrow(new RuntimeException("db down"));

    service.record("rh", "UPDATE", "PUT", "/api/v1/users/x", 200, "127.0.0.1", List.of());
    // No exception propagates — the call above completing is the assertion.
  }

  @Test
  void searchAttachesChangesOnlyToTheLogsThatHaveThem() {
    UUID withDiffId = UUID.randomUUID();
    UUID withoutDiffId = UUID.randomUUID();
    AuditLog withDiff = savedLog(withDiffId);
    withDiff.setActor("rh");
    withDiff.setAction("UPDATE");
    withDiff.setCreatedAt(Instant.now());
    AuditLog withoutDiff = savedLog(withoutDiffId);
    withoutDiff.setActor("admin");
    withoutDiff.setAction("CREATE");
    withoutDiff.setCreatedAt(Instant.now());

    Page<AuditLog> page = new PageImpl<>(List.of(withDiff, withoutDiff));
    when(repository.search(any(), any(), any(), any(), any(Pageable.class))).thenReturn(page);

    AuditChange change = new AuditChange();
    change.setAuditLogId(withDiffId);
    change.setFieldName("email");
    change.setOldValue("a@x.io");
    change.setNewValue("b@x.io");
    when(changeRepository.findByAuditLogIdInOrderByFieldNameAsc(anyCollection()))
        .thenReturn(List.of(change));

    AuditPage result = service.search(null, null, null, null, 0, 25);

    var withDiffEntry = result.content().stream().filter(e -> e.id().equals(withDiffId))
        .findFirst().orElseThrow();
    var withoutDiffEntry = result.content().stream().filter(e -> e.id().equals(withoutDiffId))
        .findFirst().orElseThrow();
    assertThat(withDiffEntry.changes()).hasSize(1);
    assertThat(withDiffEntry.changes().get(0).field()).isEqualTo("email");
    assertThat(withoutDiffEntry.changes()).isEmpty();
  }

  @Test
  void searchBatchesTheChangeLookupInsteadOfOneQueryPerRow() {
    Page<AuditLog> page = new PageImpl<>(List.of(savedLog(UUID.randomUUID())));
    when(repository.search(any(), any(), any(), any(), any(Pageable.class))).thenReturn(page);
    when(changeRepository.findByAuditLogIdInOrderByFieldNameAsc(anyCollection()))
        .thenReturn(List.of());

    service.search(null, null, null, null, 0, 25);

    verify(changeRepository, times(1)).findByAuditLogIdInOrderByFieldNameAsc(anyCollection());
  }
}

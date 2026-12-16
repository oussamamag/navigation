package com.navigation.audit.service;

import com.navigation.audit.domain.AuditChange;
import com.navigation.audit.domain.AuditLog;
import com.navigation.audit.repository.AuditChangeRepository;
import com.navigation.audit.repository.AuditLogRepository;
import com.navigation.audit.web.AuditDtos.AuditChangeResponse;
import com.navigation.audit.web.AuditDtos.AuditLogResponse;
import com.navigation.audit.web.AuditDtos.AuditPage;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Writes and queries audit records. Writes never break the audited request. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

  private final AuditLogRepository repository;
  private final AuditChangeRepository changeRepository;

  /** Persist an audit event in its own transaction; swallow failures (audit must not break flow). */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(String actor, String action, String method, String path, Integer status,
      String ip) {
    record(actor, action, method, path, status, ip, List.of());
  }

  /**
   * Same as {@link #record(String, String, String, String, Integer, String)}, plus an optional
   * before/after field diff (SPEC §9.4) staged by the mutating service via
   * {@link AuditChangeTracker}. The diff is only persisted when the request actually succeeded
   * (2xx) — a diff computed before a later validation failure rolled the entity change back would
   * otherwise describe a change that never happened.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(String actor, String action, String method, String path, Integer status,
      String ip, List<FieldChange> changes) {
    try {
      AuditLog entry = new AuditLog();
      entry.setActor(actor == null || actor.isBlank() ? "anonymous" : actor);
      entry.setAction(action);
      entry.setHttpMethod(method);
      entry.setPath(path);
      entry.setStatusCode(status);
      entry.setIp(ip);
      AuditLog saved = repository.save(entry);
      if (changes != null && !changes.isEmpty() && status != null && status >= 200 && status < 300) {
        for (FieldChange change : changes) {
          AuditChange row = new AuditChange();
          row.setAuditLogId(saved.getId());
          row.setFieldName(change.field());
          row.setOldValue(change.oldValue());
          row.setNewValue(change.newValue());
          changeRepository.save(row);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Failed to write audit log for {} {} by {}: {}", method, path, actor, e.getMessage());
    }
  }

  /**
   * Convenience for successful logins (actor is known even though the request is anonymous).
   * Annotated transactional so it is a proxied entry point — the login runs in a read-only
   * transaction, and this new one lets the audit row actually flush.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordLogin(String username) {
    recordLogin(username, "/api/v1/auth/login");
  }

  /** Same as {@link #recordLogin(String)} but for the MFA-verify completion of a login. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordLogin(String username, String path) {
    AuditLog entry = new AuditLog();
    entry.setActor(username);
    entry.setAction("LOGIN");
    entry.setHttpMethod("POST");
    entry.setPath(path);
    entry.setStatusCode(200);
    entry.setIp(currentIp());
    repository.save(entry);
  }

  private static final Instant MIN = Instant.EPOCH;
  private static final Instant MAX = Instant.parse("9999-12-31T23:59:59Z");

  @Transactional(readOnly = true)
  public AuditPage search(String actor, String action, Instant from, Instant to, int page,
      int size) {
    // Sort is expressed in the @Query; keep the Pageable sort empty to avoid a duplicate clause.
    Pageable pageable = PageRequest.of(page, size);
    var result = repository.search(
        actor == null ? "" : actor.trim(),
        action == null ? "" : action.trim(),
        from == null ? MIN : from,
        to == null ? MAX : to,
        pageable);
    List<UUID> ids = result.getContent().stream().map(AuditLog::getId).toList();
    // Single batch fetch for the whole page rather than one query per row (SPEC §9.4): most rows
    // have no diff at all (CREATE/DELETE/ACTION, or an UPDATE on an entity outside the audited
    // set), so this stays cheap in the common case.
    Map<UUID, List<AuditChangeResponse>> changesByLog = changeRepository
        .findByAuditLogIdInOrderByFieldNameAsc(ids).stream()
        .collect(Collectors.groupingBy(AuditChange::getAuditLogId,
            Collectors.mapping(
                c -> new AuditChangeResponse(c.getFieldName(), c.getOldValue(), c.getNewValue()),
                Collectors.toList())));
    var content = result.getContent().stream()
        .map(a -> new AuditLogResponse(
            a.getId(), a.getCreatedAt(), a.getActor(), a.getAction(),
            a.getHttpMethod(), a.getPath(), a.getStatusCode(), a.getIp(),
            changesByLog.getOrDefault(a.getId(), List.of())))
        .toList();
    return new AuditPage(content, result.getTotalElements(), page, size);
  }

  private static String currentIp() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
      return clientIp(attrs.getRequest());
    }
    return null;
  }

  public static String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }
}

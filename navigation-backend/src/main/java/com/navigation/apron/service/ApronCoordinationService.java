package com.navigation.apron.service;

import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.domain.AlertType;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.apron.domain.ApronLog;
import com.navigation.apron.domain.CoordinationAction;
import com.navigation.apron.domain.CoordinationStatus;
import com.navigation.apron.domain.CoordinationTarget;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.apron.web.ApronDtos.ApronLogPage;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Apron log → inter-service coordination routing (cahier des charges §8.2). A lightweight state
 * machine on top of the existing {@link ApronLog} row (see its {@code coordination*} fields) —
 * not a generic ticketing system: routing + acknowledge/resolve/reject, nothing more.
 *
 * <pre>
 *   (unrouted) --route--&gt; ROUTED --acknowledge--&gt; ACKNOWLEDGED --resolve--&gt; RESOLVED
 *                          ROUTED --reject-------------------------------&gt; REJECTED
 *                                   ACKNOWLEDGED --reject----------------&gt; REJECTED
 * </pre>
 *
 * <p>RESOLVED/REJECTED are terminal but not a dead end — {@link #route} may fire again on the same
 * entry once it is no longer {@code ROUTED}/{@code ACKNOWLEDGED} (i.e. inactive), so a rejected
 * coordination can be re-routed (to the same or a different service) after the sender follows up.
 *
 * <p>Routing raises an {@link Alert} (type {@code APRON_COORDINATION}) via the existing alert
 * center so the receiving service notices without a second notification mechanism; resolving or
 * rejecting the coordination acknowledges that same alert so it does not linger once handled.
 */
@Service
@RequiredArgsConstructor
public class ApronCoordinationService {

  /** Routing is "in flight" in these states — a new route call is rejected until it clears. */
  private static final Set<CoordinationStatus> ACTIVE =
      Set.of(CoordinationStatus.ROUTED, CoordinationStatus.ACKNOWLEDGED);

  /** Legal transitions: {@code action -> (from -> to)}. Anything absent is illegal. */
  private static final Map<CoordinationAction, Map<CoordinationStatus, CoordinationStatus>> TRANSITIONS =
      Map.of(
          CoordinationAction.ACKNOWLEDGE,
          Map.of(CoordinationStatus.ROUTED, CoordinationStatus.ACKNOWLEDGED),
          CoordinationAction.RESOLVE,
          Map.of(CoordinationStatus.ACKNOWLEDGED, CoordinationStatus.RESOLVED),
          CoordinationAction.REJECT,
          Map.of(
              CoordinationStatus.ROUTED, CoordinationStatus.REJECTED,
              CoordinationStatus.ACKNOWLEDGED, CoordinationStatus.REJECTED));

  private final ApronLogRepository logs;
  private final AlertRepository alerts;

  @Transactional
  public ApronLogResponse route(UUID id, CoordinationTarget target, String note, String actor) {
    ApronLog entry = requireLog(id);
    if (entry.getCoordinationStatus() != null && ACTIVE.contains(entry.getCoordinationStatus())) {
      throw new ConflictException("Entry is already routed to " + entry.getCoordinationTarget()
          + " and awaiting a response (" + entry.getCoordinationStatus() + ")");
    }
    entry.setCoordinationTarget(target);
    entry.setCoordinationStatus(CoordinationStatus.ROUTED);
    entry.setCoordinationNote(trimToNull(note));
    entry.setCoordinationRoutedBy(actor);
    entry.setCoordinationRoutedAt(Instant.now());
    entry.setCoordinationResolutionNote(null);
    entry.setCoordinationRespondedBy(null);
    entry.setCoordinationRespondedAt(null);
    ApronLog saved = logs.save(entry);

    // Surface it in the existing alert center (SPEC §19.1) rather than a second notification
    // mechanism. dedupe_key is UNIQUE, and the same log entry can be re-routed after a terminal
    // state (RESOLVED/REJECTED already closed the previous alert) — so this upserts by key
    // instead of always inserting, which would violate the unique constraint on re-route.
    Alert alert = alerts.findByDedupeKey(dedupeKey(saved.getId())).orElseGet(Alert::new);
    alert.setType(AlertType.APRON_COORDINATION);
    alert.setSeverity(AlertSeverity.WARNING);
    alert.setTitle("Coordination à traiter — " + target);
    alert.setMessage(saved.getMessage()
        + (saved.getCoordinationNote() == null ? "" : " · " + saved.getCoordinationNote()));
    alert.setSourceRef(saved.getFlightNumber());
    alert.setDedupeKey(dedupeKey(saved.getId()));
    alert.setStatus(AlertStatus.OPEN);
    alert.setAcknowledgedBy(null);
    alert.setAcknowledgedAt(null);
    alerts.save(alert);

    return ApronService.toResponse(saved);
  }

  @Transactional
  public ApronLogResponse transition(UUID id, CoordinationAction action, String reason, String actor) {
    if (action == CoordinationAction.REJECT && (reason == null || reason.isBlank())) {
      throw new IllegalArgumentException("A reason is required to reject a coordination request");
    }
    ApronLog entry = requireLog(id);
    CoordinationStatus from = entry.getCoordinationStatus();
    CoordinationStatus to = from == null ? null : TRANSITIONS.getOrDefault(action, Map.of()).get(from);
    if (to == null) {
      throw new ConflictException(
          "Illegal transition: cannot " + action + " a coordination in state " + from);
    }
    entry.setCoordinationStatus(to);
    entry.setCoordinationRespondedBy(actor);
    entry.setCoordinationRespondedAt(Instant.now());
    if (action == CoordinationAction.REJECT) {
      entry.setCoordinationResolutionNote(reason.trim());
    }
    ApronLog saved = logs.save(entry);

    if (to == CoordinationStatus.RESOLVED || to == CoordinationStatus.REJECTED) {
      closeAlertIfOpen(saved.getId(), actor);
    }
    return ApronService.toResponse(saved);
  }

  /** Coordination entries routed to any of {@code callerTargets} — "my inbox" (SPEC §8.2). */
  @Transactional(readOnly = true)
  public ApronLogPage inbox(Set<CoordinationTarget> callerTargets, CoordinationStatus status, int page, int size) {
    if (callerTargets.isEmpty()) {
      return new ApronLogPage(List.of(), 0, page, size);
    }
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "coordinationRoutedAt"));
    Specification<ApronLog> spec = (root, q, cb) -> {
      List<Predicate> p = new ArrayList<>();
      p.add(root.get("coordinationTarget").in(callerTargets));
      if (status != null) {
        p.add(cb.equal(root.get("coordinationStatus"), status));
      } else {
        p.add(cb.isNotNull(root.get("coordinationStatus")));
      }
      return cb.and(p.toArray(Predicate[]::new));
    };
    Page<ApronLog> result = logs.findAll(spec, pageable);
    return new ApronLogPage(
        result.getContent().stream().map(ApronService::toResponse).toList(),
        result.getTotalElements(), page, size);
  }

  // --- helpers --------------------------------------------------------------

  private void closeAlertIfOpen(UUID logId, String actor) {
    alerts.findByDedupeKey(dedupeKey(logId)).ifPresent(a -> {
      if (a.getStatus() == AlertStatus.OPEN) {
        a.setStatus(AlertStatus.ACKNOWLEDGED);
        a.setAcknowledgedBy(actor);
        a.setAcknowledgedAt(Instant.now());
        alerts.save(a);
      }
    });
  }

  private static String dedupeKey(UUID logId) {
    return "APRON_COORD:" + logId;
  }

  private ApronLog requireLog(UUID id) {
    return logs.findById(id)
        .orElseThrow(() -> new NotFoundException("Log entry not found: " + id));
  }

  private static String trimToNull(String s) {
    if (s == null) {
      return null;
    }
    String t = s.trim();
    return t.isEmpty() ? null : t;
  }
}

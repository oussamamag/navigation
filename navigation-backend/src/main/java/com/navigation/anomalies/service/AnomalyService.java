package com.navigation.anomalies.service;

import com.navigation.anomalies.domain.Anomaly;
import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyPage;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyResponse;
import com.navigation.anomalies.web.AnomalyDtos.ReviewNotice;
import com.navigation.common.exception.NotFoundException;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read + human-review operations over anomaly candidates (SPEC §3.10 / §6.2).
 *
 * <p>The engine ({@link AnomalyDetector}) surfaces candidates; the review decisions here are the
 * ONLY way a candidate leaves {@code NEW}. Both {@code confirm} and {@code dismiss} record the
 * reviewer, timestamp and comment for traceability, and are auto-audited by the interceptor as
 * mutating {@code /api/} calls.
 */
@Service
@RequiredArgsConstructor
public class AnomalyService {

  private final AnomalyRepository anomalies;
  private final AnomalyDetector detector;

  @Transactional(readOnly = true)
  public AnomalyPage list(AnomalyReviewStatus status, int page, int size) {
    Specification<Anomaly> spec = (root, q, cb) ->
        status == null ? cb.conjunction() : cb.equal(root.get("reviewStatus"), status);
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "detectedAt"));
    Page<Anomaly> result = anomalies.findAll(spec, pageable);
    return new AnomalyPage(
        result.getContent().stream().map(AnomalyService::toResponse).toList(),
        result.getTotalElements(), page, size, ReviewNotice.standard());
  }

  @Transactional(readOnly = true)
  public long newCount() {
    return anomalies.countByReviewStatus(AnomalyReviewStatus.NEW);
  }

  /** Human review: confirm a candidate as a genuine anomaly. Comment optional. */
  @Transactional
  public AnomalyResponse confirm(UUID id, String username, String comment) {
    return review(id, AnomalyReviewStatus.CONFIRMED, username, comment);
  }

  /** Human review: dismiss a candidate as a false positive. Comment required (see controller). */
  @Transactional
  public AnomalyResponse dismiss(UUID id, String username, String comment) {
    return review(id, AnomalyReviewStatus.DISMISSED, username, comment);
  }

  @Transactional
  public int refresh() {
    return detector.generateAll();
  }

  private AnomalyResponse review(
      UUID id, AnomalyReviewStatus decision, String username, String comment) {
    Anomaly a = anomalies.findById(id)
        .orElseThrow(() -> new NotFoundException("Anomaly not found: " + id));
    a.setReviewStatus(decision);
    a.setReviewedBy(username);
    a.setReviewedAt(Instant.now());
    a.setReviewComment(comment == null || comment.isBlank() ? null : comment.trim());
    return toResponse(anomalies.save(a));
  }

  private static AnomalyResponse toResponse(Anomaly a) {
    return new AnomalyResponse(
        a.getId(), a.getType(), a.getSeverity(), a.getTitle(), a.getDetail(), a.getMetric(),
        a.getSourceRef(), a.getDetectedAt(), a.getReviewStatus(), a.getReviewedBy(),
        a.getReviewedAt(), a.getReviewComment());
  }
}

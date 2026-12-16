package com.navigation.alerts.service;

import com.navigation.alerts.domain.Alert;
import com.navigation.alerts.domain.AlertStatus;
import com.navigation.alerts.repository.AlertRepository;
import com.navigation.alerts.web.AlertDtos.AlertPage;
import com.navigation.alerts.web.AlertDtos.AlertResponse;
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

@Service
@RequiredArgsConstructor
public class AlertService {

  private final AlertRepository alerts;
  private final AlertGenerator generator;

  @Transactional(readOnly = true)
  public AlertPage list(AlertStatus status, int page, int size) {
    Specification<Alert> spec = (root, q, cb) ->
        status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    Page<Alert> result = alerts.findAll(spec, pageable);
    return new AlertPage(
        result.getContent().stream().map(AlertService::toResponse).toList(),
        result.getTotalElements(), page, size);
  }

  @Transactional(readOnly = true)
  public long openCount() {
    return alerts.countByStatus(AlertStatus.OPEN);
  }

  @Transactional
  public AlertResponse acknowledge(UUID id, String username) {
    Alert alert = alerts.findById(id)
        .orElseThrow(() -> new NotFoundException("Alert not found: " + id));
    alert.setStatus(AlertStatus.ACKNOWLEDGED);
    alert.setAcknowledgedBy(username);
    alert.setAcknowledgedAt(Instant.now());
    return toResponse(alerts.save(alert));
  }

  @Transactional
  public int refresh() {
    return generator.generateAll();
  }

  private static AlertResponse toResponse(Alert a) {
    return new AlertResponse(
        a.getId(), a.getType(), a.getSeverity(), a.getTitle(), a.getMessage(),
        a.getSourceRef(), a.getStatus(), a.getAcknowledgedBy(), a.getAcknowledgedAt(),
        a.getCreatedAt());
  }
}

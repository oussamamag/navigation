package com.navigation.alerts.event;

import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertType;
import java.time.Instant;
import java.util.UUID;

/**
 * Published when {@code AlertGenerator} raises a new CRITICAL alert (SPEC §19.1 alert center).
 * {@code WebhookNotifier} listens for this, after commit, to notify the admin-configured external
 * URL (cahier des charges §9.5 "intégration possible avec systèmes tiers"). Only CRITICAL alerts
 * are notified — WARNING/INFO alerts stay inside the alert center, the same severity-based
 * triage the UI already uses, so an external system is only woken up for something that actually
 * needs attention.
 */
public record CriticalAlertRaisedEvent(
    UUID alertId,
    AlertType type,
    AlertSeverity severity,
    String title,
    String message,
    String sourceRef,
    Instant occurredAt) {}

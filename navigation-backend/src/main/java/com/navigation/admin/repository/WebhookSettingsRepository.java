package com.navigation.admin.repository;

import com.navigation.admin.domain.WebhookSettings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookSettingsRepository extends JpaRepository<WebhookSettings, UUID> {

  /** The single settings row, oldest first — there should only ever be one (seeded once). */
  Optional<WebhookSettings> findFirstByOrderByCreatedAtAsc();
}

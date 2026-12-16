package com.navigation.ai.rag;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Migration unique de l'index vectoriel : les passages indexés avant l'ajout du préfixe
 * « search_document: » (nomic-embed-text) ont des vecteurs calculés sans lui, donc moins bien
 * comparables aux questions préfixées. Au démarrage, s'il en reste, tout est réindexé une fois,
 * en arrière-plan ; ensuite il n'en reste plus et rien ne se passe. Sans table pgvector (tests,
 * poste local sans pgvector), la vérification échoue proprement et est ignorée.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LegacyIndexMigration {

  private final JdbcTemplate jdbc;
  private final DocumentIndexer indexer;

  @Async
  @EventListener(ApplicationReadyEvent.class)
  public void reindexLegacyChunks() {
    long legacy;
    try {
      Long count = jdbc.queryForObject(
          "select count(*) from vector_store where content not like ?", Long.class,
          DocumentIndexer.DOCUMENT_PREFIX + "%");
      legacy = count == null ? 0 : count;
    } catch (RuntimeException e) {
      log.debug("Vérification de l'index vectoriel ignorée : {}", e.getMessage());
      return;
    }
    if (legacy == 0) {
      return;
    }
    log.info("{} passage(s) indexé(s) sans préfixe nomic : réindexation complète", legacy);
    int indexed = indexer.reindexAll();
    log.info("Réindexation terminée : {} document(s) indexé(s)", indexed);
  }
}

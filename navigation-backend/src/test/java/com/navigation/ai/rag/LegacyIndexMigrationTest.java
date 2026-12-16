package com.navigation.ai.rag;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Au démarrage, les passages indexés sans préfixe nomic sont réindexés une seule fois. */
class LegacyIndexMigrationTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final DocumentIndexer indexer = mock(DocumentIndexer.class);
  private final LegacyIndexMigration migration = new LegacyIndexMigration(jdbc, indexer);

  @Test
  void legacyChunksTriggerAFullReindex() {
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(4L);
    migration.reindexLegacyChunks();
    verify(indexer).reindexAll();
  }

  @Test
  void anUpToDateIndexIsLeftAlone() {
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
    migration.reindexLegacyChunks();
    verify(indexer, never()).reindexAll();
  }

  @Test
  void withoutAVectorTableNothingHappens() {
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
        .thenThrow(new org.springframework.jdbc.BadSqlGrammarException("x", "select", new java.sql.SQLException()));
    migration.reindexLegacyChunks();
    verify(indexer, never()).reindexAll();
  }
}

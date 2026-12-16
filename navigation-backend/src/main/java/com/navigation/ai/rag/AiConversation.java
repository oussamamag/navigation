package com.navigation.ai.rag;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * A traceable AI interaction (SPEC §6.2 rule 4): who asked what, the answer, the model used, and
 * the source documents cited. Kept so every AI result stays auditable.
 */
@Entity
@Table(name = "ai_conversations")
@Getter
@Setter
public class AiConversation extends AuditableEntity {

  @Column(name = "actor", nullable = false, length = 64)
  private String actor;

  /**
   * Which AI feature produced this row (ASK, SUMMARY, SYNTHESIS, REPORT_DRAFT, STATS_INSIGHT,
   * CLASSIFICATION — SPEC §8.8). Defaults to ASK so rows created before this column existed
   * (the original RAG chat) stay correctly labelled.
   */
  @Column(name = "kind", nullable = false, length = 40)
  private String kind = "ASK";

  @Column(name = "question", nullable = false, length = 2000)
  private String question;

  @Column(name = "answer", length = 8000)
  private String answer;

  /**
   * The exact grounding data handed to the LLM (log entries, aggregated figures, document
   * excerpt…), kept verbatim for traceability (SPEC §6.2 rule 4) independently of
   * {@link #question}'s 2000-char limit. Null for features where {@code question} already is
   * the grounding (e.g. the single-document summary).
   */
  @Column(name = "context", columnDefinition = "text")
  private String context;

  /**
   * The conversation thread this exchange belongs to (assistant memory). Null for one-off features
   * (summary, report draft…) and for exchanges recorded before conversation memory existed.
   */
  @Column(name = "thread_id")
  private UUID threadId;

  @Column(name = "provider", length = 32)
  private String provider;

  @Column(name = "model", length = 64)
  private String model;

  @OneToMany(mappedBy = "conversation", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<AiReference> references = new ArrayList<>();
}

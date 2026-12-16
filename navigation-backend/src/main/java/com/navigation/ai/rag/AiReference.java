package com.navigation.ai.rag;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** A source document cited in an AI answer (grounding/citation — SPEC §6.2 rule 2). */
@Entity
@Table(name = "ai_references")
@Getter
@Setter
public class AiReference extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "conversation_id", nullable = false)
  private AiConversation conversation;

  @Column(name = "document_id")
  private UUID documentId;

  @Column(name = "document_title", length = 200)
  private String documentTitle;

  @Column(name = "version_number")
  private Integer versionNumber;
}

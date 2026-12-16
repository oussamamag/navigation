package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/** A managed document (GED). Its binary content is held in versions (SPEC §8.6). */
@Entity
@Table(name = "documents")
@Getter
@Setter
public class Document extends AuditableEntity {

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "description", length = 1000)
  private String description;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "category_id", nullable = false)
  private DocumentCategory category;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "document_tags", joinColumns = @JoinColumn(name = "document_id"))
  @Column(name = "tag", length = 64)
  private Set<String> tags = new LinkedHashSet<>();

  /** AIS classification (SPEC §3.5). Non-AIS documents keep the default {@link AisType#OTHER}. */
  @Enumerated(EnumType.STRING)
  @Column(name = "ais_type", nullable = false, length = 16)
  private AisType aisType = AisType.OTHER;

  /** AIS publication reference, e.g. {@code AIP GEN 1.1}. */
  @Column(name = "reference", length = 120)
  private String reference;

  /** Date the AIS content becomes effective (AIRAC / effective date). */
  @Column(name = "effective_date")
  private LocalDate effectiveDate;

  /** Date the AIS content is withdrawn / superseded; null when open-ended. */
  @Column(name = "expiry_date")
  private LocalDate expiryDate;

  /** AIS revision label, e.g. {@code 3} or {@code Rev C}. */
  @Column(name = "revision", length = 32)
  private String revision;

  /**
   * Validation-workflow state (SPEC §3.8, Phase 3B). New documents start in
   * {@link ValidationState#DRAFT}; rows migrated from before 3B default to
   * {@link ValidationState#PUBLISHED} so the existing GED stays visible.
   */
  @Enumerated(EnumType.STRING)
  @Column(name = "validation_state", nullable = false, length = 20)
  private ValidationState validationState = ValidationState.DRAFT;

  @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("versionNumber ASC")
  private List<DocumentVersion> versions = new ArrayList<>();

  /**
   * Plain text extracted (Tika) from the latest version, written by {@code
   * com.navigation.ai.rag.DocumentIndexer} after it re-indexes the document for RAG — reused here
   * rather than re-extracted, purely to feed the generated {@code search_vector} column behind the
   * full-text search filter (SPEC §8.6 "recherche avancée"). Never exposed over HTTP.
   */
  @Column(name = "content_text", columnDefinition = "text")
  private String contentText;
}

package com.navigation.documents.repository;

import com.navigation.documents.domain.DocumentApprovalStep;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentApprovalStepRepository
    extends JpaRepository<DocumentApprovalStep, UUID> {

  /** The document's validation history, oldest transition first. */
  List<DocumentApprovalStep> findByDocumentIdOrderByDecidedAtAsc(UUID documentId);
}

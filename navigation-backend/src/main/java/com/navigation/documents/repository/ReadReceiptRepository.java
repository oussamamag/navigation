package com.navigation.documents.repository;

import com.navigation.documents.domain.ReadReceipt;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReadReceiptRepository extends JpaRepository<ReadReceipt, UUID> {

  Optional<ReadReceipt> findByDocumentIdAndUserLogin(UUID documentId, String userLogin);

  boolean existsByDocumentIdAndUserLogin(UUID documentId, String userLogin);

  List<ReadReceipt> findByDocumentIdOrderByReadAtAsc(UUID documentId);
}

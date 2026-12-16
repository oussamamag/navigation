package com.navigation.documents.repository;

import com.navigation.documents.domain.DocumentCategory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentCategoryRepository extends JpaRepository<DocumentCategory, UUID> {

  Optional<DocumentCategory> findByCode(String code);

  boolean existsByCode(String code);

  List<DocumentCategory> findAllByActiveTrueOrderByNameAsc();
}

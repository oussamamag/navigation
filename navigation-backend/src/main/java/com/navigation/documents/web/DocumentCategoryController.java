package com.navigation.documents.web;

import com.navigation.documents.repository.DocumentCategoryRepository;
import com.navigation.documents.web.DocumentDtos.CategoryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only ACTIVE documentary categories for the upload/filter pickers. Deactivated categories
 * (Admin module, SPEC §9.3) are deliberately excluded here — see
 * {@code com.navigation.admin.web.AdminReferenceDataController} for the full admin view/CRUD.
 */
@Tag(name = "Documents")
@RestController
@RequestMapping("/api/v1/document-categories")
@RequiredArgsConstructor
public class DocumentCategoryController {

  private final DocumentCategoryRepository categories;

  @Operation(summary = "List active documentary categories")
  @GetMapping
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public List<CategoryResponse> list() {
    return categories.findAllByActiveTrueOrderByNameAsc().stream()
        .map(c -> new CategoryResponse(c.getCode(), c.getName()))
        .toList();
  }
}

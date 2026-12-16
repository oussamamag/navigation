package com.navigation.documents.web;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.service.DocumentService;
import com.navigation.documents.service.DownloadPayload;
import com.navigation.documents.web.DocumentDtos.AccessLogEntry;
import com.navigation.documents.web.DocumentDtos.AisMetadata;
import com.navigation.documents.web.DocumentDtos.DocumentDetailResponse;
import com.navigation.documents.web.DocumentDtos.DocumentMetadataRequest;
import com.navigation.documents.web.DocumentDtos.DocumentResponse;
import com.navigation.documents.web.DocumentDtos.DocumentVersionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Document management / GED (SPEC §8.6). All access guarded by DOCUMENTS:* and downloads logged. */
@Tag(name = "Documents")
@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
public class DocumentController {

  private final DocumentService documentService;

  @Operation(summary = "Search documents: text (title/description/content), category, AIS type, "
      + "validation state and/or created/published date range (SPEC §8.6 'recherche avancée'). "
      + "ARCHIVED documents are excluded unless includeArchived=true or validationState=ARCHIVED.")
  @GetMapping
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public List<DocumentResponse> search(
      @RequestParam(required = false) String query,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) AisType aisType,
      @RequestParam(required = false) ValidationState validationState,
      @RequestParam(required = false, defaultValue = "false") boolean includeArchived,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate createdFrom,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate createdTo,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate publishedFrom,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate publishedTo) {
    return documentService.search(query, category, aisType, validationState, includeArchived,
        createdFrom, createdTo, publishedFrom, publishedTo);
  }

  @Operation(summary = "Get a document with its version history")
  @GetMapping("/{id}")
  @PreAuthorize("hasPermission('DOCUMENTS','READ') and @docVisibility.canRead(#id, authentication)")
  public DocumentDetailResponse get(@PathVariable UUID id) {
    return documentService.get(id);
  }

  @Operation(summary = "Upload a new document (creates version 1)")
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasPermission('DOCUMENTS','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public DocumentDetailResponse create(
      @RequestParam String title,
      @RequestParam String categoryCode,
      @RequestParam(required = false) String description,
      @RequestParam(required = false) Set<String> tags,
      @RequestParam(required = false) AisType aisType,
      @RequestParam(required = false) String reference,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate effectiveDate,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(iso =
              org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
          java.time.LocalDate expiryDate,
      @RequestParam(required = false) String revision,
      @RequestPart("file") MultipartFile file) {
    AisMetadata ais = new AisMetadata(aisType, reference, effectiveDate, expiryDate, revision);
    return documentService.create(title, categoryCode, description, tags, ais, file);
  }

  @Operation(summary = "Update document metadata (title, category, description, tags)")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('DOCUMENTS','UPDATE')")
  public DocumentDetailResponse update(
      @PathVariable UUID id, @Valid @RequestBody DocumentMetadataRequest request) {
    return documentService.updateMetadata(id, request);
  }

  @Operation(summary = "Upload a new version of a document")
  @PostMapping(value = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasPermission('DOCUMENTS','UPDATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public DocumentVersionResponse addVersion(
      @PathVariable UUID id,
      @RequestParam(required = false) String note,
      @RequestPart("file") MultipartFile file) {
    return documentService.addVersion(id, file, note);
  }

  @Operation(summary = "Download a document (latest version, or ?version=N)")
  @GetMapping("/{id}/download")
  @PreAuthorize("hasPermission('DOCUMENTS','READ') and @docVisibility.canRead(#id, authentication)")
  public ResponseEntity<Resource> download(
      @PathVariable UUID id, @RequestParam(required = false) Integer version) {
    DownloadPayload p = documentService.download(id, version);
    MediaType type = p.contentType() == null
        ? MediaType.APPLICATION_OCTET_STREAM
        : MediaType.parseMediaType(p.contentType());
    return ResponseEntity.ok()
        .contentType(type)
        .contentLength(p.size())
        // Nom fourni à l'envoi : encodé (guillemets, accents) au lieu d'être recopié tel quel.
        .header(HttpHeaders.CONTENT_DISPOSITION, org.springframework.http.ContentDisposition
            .attachment().filename(p.fileName(), java.nio.charset.StandardCharsets.UTF_8)
            .build().toString())
        .body(p.resource());
  }

  @Operation(summary = "Access history: who downloaded which version, and when (SPEC §8.6/§9.4)")
  @GetMapping("/{id}/access-log")
  @PreAuthorize("hasPermission('DOCUMENTS','VALIDATE')")
  public List<AccessLogEntry> accessLog(@PathVariable UUID id) {
    return documentService.accessLog(id);
  }

  @Operation(summary = "Delete a document and all its versions")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('DOCUMENTS','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    documentService.delete(id);
  }
}

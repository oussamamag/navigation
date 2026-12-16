package com.navigation.documents.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.ValidationState;
import com.navigation.documents.repository.DocumentAccessLogRepository;
import com.navigation.documents.repository.DocumentCategoryRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Covers the SPEC §8.6 "recherche avancée" extension of document search: enum/empty-string
 * normalisation into the native query (see DocumentRepository#search) and pass-through of the new
 * includeArchived/date-range filters.
 */
@ExtendWith(MockitoExtension.class)
class DocumentServiceImplTest {

  @Mock private DocumentRepository documents;
  @Mock private DocumentCategoryRepository categories;
  @Mock private DocumentAccessLogRepository accessLog;
  @Mock private DocumentStorage storage;
  @Mock private ApplicationEventPublisher events;
  @InjectMocks private DocumentServiceImpl service;

  @Test
  void searchWithNoFiltersPassesEmptyStringsAndNullDates() {
    when(documents.search(eq(""), eq(""), eq(""), eq(""), eq(false), any(), any(), any(), any()))
        .thenReturn(List.of());

    service.search(null, null, null, null, false, null, null, null, null);

    verify(documents).search("", "", "", "", false, null, null, null, null);
  }

  @Test
  void searchConvertsEnumsToNamesAndTrimsFreeText() {
    when(documents.search(any(), any(), any(), any(), any(Boolean.class), any(), any(), any(), any()))
        .thenReturn(List.of());

    LocalDate from = LocalDate.of(2026, 1, 1);
    LocalDate to = LocalDate.of(2026, 12, 31);
    service.search("  AIP  ", "AIS", AisType.AIP, ValidationState.PUBLISHED, true, from, to, null, null);

    verify(documents).search("AIP", "AIS", "AIP", "PUBLISHED", true, from, to, null, null);
  }

  @Test
  void includeArchivedDefaultsToFalseWhenExplicitlyRequestingArchivedState() {
    when(documents.search(any(), any(), any(), any(), any(Boolean.class), any(), any(), any(), any()))
        .thenReturn(List.of());

    service.search(null, null, null, ValidationState.ARCHIVED, false, null, null, null, null);

    verify(documents).search("", "", "", "ARCHIVED", false, null, null, null, null);
  }

  @Test
  void readerOnlyListsPublishedDocumentsWhileAuthorListsAll() {
    when(documents.search(any(), any(), any(), any(), any(Boolean.class), any(), any(), any(), any()))
        .thenReturn(List.of(doc("Brouillon", ValidationState.DRAFT),
            doc("Procédure", ValidationState.PUBLISHED),
            doc("En revue", ValidationState.UNDER_REVIEW)));
    try {
      login("DOCUMENTS:READ");
      assertThat(service.search(null, null, null, null, false, null, null, null, null))
          .extracting(r -> r.title()).containsExactly("Procédure");

      login("DOCUMENTS:READ", "DOCUMENTS:CREATE");
      assertThat(service.search(null, null, null, null, false, null, null, null, null))
          .hasSize(3);
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
  }

  private static void login(String... authorities) {
    org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
        new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
            "agent", "n/a",
            java.util.Arrays.stream(authorities)
                .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new)
                .toList()));
  }

  private static com.navigation.documents.domain.Document doc(String title, ValidationState state) {
    com.navigation.documents.domain.DocumentCategory cat =
        new com.navigation.documents.domain.DocumentCategory();
    cat.setCode("AIS");
    cat.setName("AIS");
    com.navigation.documents.domain.Document d = new com.navigation.documents.domain.Document();
    d.setTitle(title);
    d.setCategory(cat);
    d.setValidationState(state);
    return d;
  }
}

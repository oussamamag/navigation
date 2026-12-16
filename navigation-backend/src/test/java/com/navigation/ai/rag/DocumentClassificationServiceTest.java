package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.ClassificationSuggestion;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.repository.DocumentCategoryRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.mock.web.MockMultipartFile;

/**
 * SPEC §8.8 "classification automatique de contenus": a suggested category only — never applied
 * server-side. Governance (SPEC §6.2): the model is only allowed to pick from the real list of
 * active categories; a suggestion that doesn't match one is surfaced as unrecognized rather than
 * silently accepted, so the frontend never pre-selects an invented category.
 */
@ExtendWith(MockitoExtension.class)
class DocumentClassificationServiceTest {

  @Mock private DocumentRepository documents;
  @Mock private DocumentCategoryRepository categories;
  @Mock private DocumentStorage storage;
  @Mock private AiConversationRepository conversations;
  @Mock(answer = Answers.RETURNS_DEEP_STUBS) private ChatClient chatClient;

  private AiService aiService;
  private DocumentClassificationService service;

  private final DocumentCategory aip = category("AIP", "Information aéronautique");
  private final DocumentCategory procedure = category("PROCEDURE", "Procédures internes");

  @BeforeEach
  void setUp() {
    ChatClient.Builder builder = mock(ChatClient.Builder.class);
    when(builder.build()).thenReturn(chatClient);
    aiService = mock(AiService.class);
    // lenient: not every test (e.g. the missing-document 404 path) reaches the code that uses
    // these — that's the point of that test, not an accident.
    org.mockito.Mockito.lenient().when(aiService.provider()).thenReturn("ollama");
    org.mockito.Mockito.lenient().when(aiService.model()).thenReturn("qwen2.5:0.5b");
    org.mockito.Mockito.lenient().when(conversations.save(any(AiConversation.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    org.mockito.Mockito.lenient().when(categories.findAllByActiveTrueOrderByNameAsc())
        .thenReturn(List.of(aip, procedure));

    service = new DocumentClassificationService(documents, categories, storage, builder, aiService, conversations);
  }

  private static DocumentCategory category(String code, String name) {
    DocumentCategory c = new DocumentCategory();
    c.setCode(code);
    c.setName(name);
    return c;
  }

  private static Document documentWith(String title, String contentText) {
    Document d = new Document();
    d.setTitle(title);
    d.setContentText(contentText);
    return d;
  }

  // --- happy path: existing document, recognized suggestion -------------------

  @Test
  void suggestsARecognizedCategoryForAnExistingDocument() {
    UUID id = UUID.randomUUID();
    Document doc = documentWith("AIP GEN 1.1", "Texte sur l'espace aérien contrôlé...");
    when(documents.findById(id)).thenReturn(Optional.of(doc));
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("CATEGORIE: AIP\nJUSTIFICATION: Concerne l'espace aérien contrôlé.");

    ClassificationSuggestion res = service.classifyExisting(id, "ais1");

    assertThat(res.recognized()).isTrue();
    assertThat(res.suggestedCategoryCode()).isEqualTo("AIP");
    assertThat(res.suggestedCategoryName()).isEqualTo("Information aéronautique");
    assertThat(res.rationale()).contains("espace aérien contrôlé");

    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    assertThat(captor.getValue().getKind()).isEqualTo("CLASSIFICATION");
    assertThat(captor.getValue().getActor()).isEqualTo("ais1");
    // Traceability: the category list offered to the model is persisted too.
    assertThat(captor.getValue().getContext()).contains("AIP - Information aéronautique")
        .contains("PROCEDURE - Procédures internes");
  }

  // --- governance: a suggestion outside the real list is never trusted ----------

  @Test
  void anInventedCategoryCodeIsNeverTreatedAsRecognized() {
    UUID id = UUID.randomUUID();
    Document doc = documentWith("Note interne", "Contenu quelconque");
    when(documents.findById(id)).thenReturn(Optional.of(doc));
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("CATEGORIE: INVENTEE\nJUSTIFICATION: Ceci n'existe pas dans la liste fournie.");

    ClassificationSuggestion res = service.classifyExisting(id, "ais1");

    assertThat(res.recognized()).isFalse();
    assertThat(res.suggestedCategoryCode()).isNull();
    assertThat(res.suggestedCategoryName()).isNull();
    // The rationale is still surfaced for a human to read, just never auto-applied.
    assertThat(res.rationale()).isNotBlank();
  }

  @Test
  void classifyExistingOnMissingDocumentThrowsNotFound() {
    UUID id = UUID.randomUUID();
    when(documents.findById(id)).thenReturn(Optional.empty());

    org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.classifyExisting(id, "ais1"))
        .isInstanceOf(NotFoundException.class);
  }

  // --- new (not-yet-created) document, classified from the raw upload -----------

  @Test
  void suggestsACategoryForANotYetCreatedDocumentFromTheUpload() {
    MockMultipartFile file = new MockMultipartFile(
        "file", "note.txt", "text/plain", "Texte de procédure interne".getBytes());
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("CATEGORIE: PROCEDURE\nJUSTIFICATION: Décrit une procédure interne.");

    ClassificationSuggestion res = service.classifyUpload("Note de service", file, "redac1");

    assertThat(res.recognized()).isTrue();
    assertThat(res.suggestedCategoryCode()).isEqualTo("PROCEDURE");
    verify(documents, org.mockito.Mockito.never()).save(any());
    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    assertThat(captor.getValue().getQuestion()).contains("Note de service");
  }

  // --- validation-fail-equivalent: no active categories to offer -----------------

  @Test
  void withNoActiveCategoriesTheSuggestionIsNeverRecognized() {
    when(categories.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of());
    UUID id = UUID.randomUUID();
    when(documents.findById(id)).thenReturn(Optional.of(documentWith("Note", "contenu")));
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("CATEGORIE: AIP\nJUSTIFICATION: Aucune catégorie disponible.");

    ClassificationSuggestion res = service.classifyExisting(id, "ais1");

    assertThat(res.recognized()).isFalse();
    assertThat(res.suggestedCategoryCode()).isNull();
  }
}

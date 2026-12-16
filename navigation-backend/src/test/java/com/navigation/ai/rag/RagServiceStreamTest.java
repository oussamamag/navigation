package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.navigation.ai.AiService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import reactor.core.publisher.Flux;

/** Réponse progressive : mêmes règles que /ask (sources, refus, enregistrement), affichage au fil de l'eau. */
@ExtendWith(MockitoExtension.class)
class RagServiceStreamTest {

  @Mock private DocumentIndexer indexer;
  @Mock private AiConversationRepository conversations;
  @Mock(answer = Answers.RETURNS_DEEP_STUBS) private ChatClient chatClient;

  private RagService service;
  private final List<Map<String, Object>> events = new ArrayList<>();

  @BeforeEach
  void setUp() {
    ChatClient.Builder builder = mock(ChatClient.Builder.class);
    when(builder.build()).thenReturn(chatClient);
    AiService aiService = mock(AiService.class);
    when(aiService.provider()).thenReturn("ollama");
    when(aiService.model()).thenReturn("qwen2.5:0.5b");
    when(conversations.save(any(AiConversation.class))).thenAnswer(inv -> {
      AiConversation c = inv.getArgument(0);
      c.setId(java.util.UUID.randomUUID());
      return c;
    });
    service = new RagService(indexer, builder, aiService, conversations);
  }

  @Test
  void sourcesComeFirstThenTokensThenDoneAndTheFullAnswerIsRecorded() {
    when(indexer.search(eq("relève"), eq(4))).thenReturn(List.of(new Document(
        "search_document: La relève se fait 15 minutes avant la fin.",
        Map.of("documentId", "11111111-1111-1111-1111-111111111111",
            "documentTitle", "Note de service", "versionNumber", 2))));
    when(chatClient.prompt().system(anyString()).user(anyString()).stream().content())
        .thenReturn(Flux.just("La relève ", "se fait ", "15 minutes avant."));

    service.stream("relève", false, "agent1", null, events::add);

    assertThat(events).extracting(e -> e.get("type"))
        .containsExactly("meta", "token", "token", "token", "done");
    assertThat((List<?>) events.get(0).get("sources")).hasSize(1);
    ArgumentCaptor<AiConversation> saved = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(saved.capture());
    assertThat(saved.getValue().getAnswer()).isEqualTo("La relève se fait 15 minutes avant.");
    assertThat(saved.getValue().getActor()).isEqualTo("agent1");
    assertThat(saved.getValue().getReferences()).hasSize(1);
  }

  @Test
  void withNothingRelevantTheFixedRefusalIsSentWithoutCallingTheModel() {
    when(indexer.search(anyString(), eq(4))).thenReturn(List.of());

    service.stream("recette des crêpes", false, "agent1", null, events::add);

    assertThat(events).extracting(e -> e.get("type")).containsExactly("meta", "token", "done");
    assertThat(events.get(1).get("text")).isEqualTo(RagService.NOTHING_FOUND);
    verifyNoInteractions(chatClient);
  }

  @Test
  void aFigureAbsentFromTheSourcesIsReportedAsUnverified() {
    when(indexer.search(eq("relève"), eq(4))).thenReturn(List.of(new Document(
        "search_document: La relève se fait 15 minutes avant la fin.",
        Map.of("documentId", "11111111-1111-1111-1111-111111111111",
            "documentTitle", "Note de service", "versionNumber", 2))));
    when(chatClient.prompt().system(anyString()).user(anyString()).stream().content())
        .thenReturn(Flux.just("La relève se fait 20 minutes avant."));

    service.stream("relève", false, "agent1", null, events::add);

    Map<String, Object> done = events.get(events.size() - 1);
    assertThat(done.get("type")).isEqualTo("done");
    assertThat((List<Object>) done.get("unverified")).containsExactly("20");
  }

  // --- Mémoire de conversation ------------------------------------------------------------

  private static AiConversation previous(String q, String a) {
    AiConversation c = new AiConversation();
    c.setQuestion(q);
    c.setAnswer(a);
    return c;
  }

  @Test
  void aFollowUpQuestionIsSearchedTogetherWithThePreviousQuestionAndSeesTheHistory() {
    java.util.UUID thread = java.util.UUID.randomUUID();
    when(conversations.findTop3ByThreadIdAndActorOrderByCreatedAtDesc(thread, "agent1"))
        .thenReturn(List.of(previous("Quand lève-t-on les LVP ?", "Quand la RVR repasse au-dessus de 800 m.")));
    when(indexer.search(anyString(), eq(4))).thenReturn(List.of(new Document(
        "search_document: 2.3 Levée : RVR au-dessus de 800 m pendant 15 minutes.",
        Map.of("documentId", "22222222-2222-2222-2222-222222222222",
            "documentTitle", "Procedure Tour - Basse visibilite", "versionNumber", 4))));
    ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
    when(chatClient.prompt().system(anyString()).user(userPrompt.capture()).stream().content())
        .thenReturn(Flux.just("Pendant 15 minutes."));

    service.stream("Et pendant combien de temps ?", false, "agent1", thread, events::add);

    // Recherche : la question précédente donne le sujet à la question de suivi.
    verify(indexer).search("Quand lève-t-on les LVP ?\nEt pendant combien de temps ?", 4);
    // Réponse : l'historique est fourni au modèle comme données, dans la zone protégée.
    assertThat(userPrompt.getValue())
        .contains("Échanges précédents")
        .contains("Q : Quand lève-t-on les LVP ?")
        .contains("<donnees>");
    // Le fil est conservé et enregistré.
    ArgumentCaptor<AiConversation> saved = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(saved.capture());
    assertThat(saved.getValue().getThreadId()).isEqualTo(thread);
    assertThat(events.get(events.size() - 1).get("threadId")).isEqualTo(thread.toString());
    // Les sources restent les documents, jamais l'historique.
    assertThat(saved.getValue().getReferences()).hasSize(1);
  }

  @Test
  void anotherUsersThreadIsNeverRead() {
    java.util.UUID thread = java.util.UUID.randomUUID();
    // Le fil appartient à quelqu'un d'autre : la requête filtrée par auteur ne renvoie rien.
    when(conversations.findTop3ByThreadIdAndActorOrderByCreatedAtDesc(thread, "intrus"))
        .thenReturn(List.of());
    when(indexer.search(anyString(), eq(4))).thenReturn(List.of());

    service.stream("Et pendant combien de temps ?", false, "intrus", thread, events::add);

    verify(conversations).findTop3ByThreadIdAndActorOrderByCreatedAtDesc(thread, "intrus");
    verify(indexer).search("Et pendant combien de temps ?", 4); // sans historique
  }

  @Test
  void aNewConversationGetsItsOwnThread() {
    when(indexer.search(anyString(), eq(4))).thenReturn(List.of());

    service.stream("Quand lève-t-on les LVP ?", false, "agent1", null, events::add);

    assertThat(events.get(0).get("threadId")).isNotNull();
    verify(conversations, org.mockito.Mockito.never())
        .findTop3ByThreadIdAndActorOrderByCreatedAtDesc(any(), anyString());
  }

  @Test
  void synthesisModeRetrievesMorePassages() {
    when(indexer.search(eq("NOTAM"), eq(12))).thenReturn(List.of());

    service.stream("NOTAM", true, "ais1", null, events::add);

    verify(indexer).search("NOTAM", 12);
  }
}

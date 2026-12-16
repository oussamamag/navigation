package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.AskResponse;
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

/**
 * SPEC §8.8 "synthèse d'informations" extension: a broader synthesis mode on top of the existing
 * RAG chat, grounded in retrieved document excerpts exactly like {@code ask()}, but retrieving
 * more of them (bounded) to find patterns across several documents instead of answering one
 * question. Same governance (SPEC §6.2): no excerpts → explicit refusal, never a free answer.
 */
@ExtendWith(MockitoExtension.class)
class RagServiceSynthesizeTest {

  @Mock private DocumentIndexer indexer;
  @Mock private AiConversationRepository conversations;
  @Mock(answer = Answers.RETURNS_DEEP_STUBS) private ChatClient chatClient;

  private AiService aiService;
  private RagService service;

  @BeforeEach
  void setUp() {
    ChatClient.Builder builder = mock(ChatClient.Builder.class);
    when(builder.build()).thenReturn(chatClient);
    aiService = mock(AiService.class);
    when(aiService.provider()).thenReturn("ollama");
    when(aiService.model()).thenReturn("qwen2.5:0.5b");
    when(conversations.save(org.mockito.ArgumentMatchers.any(AiConversation.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    service = new RagService(indexer, builder, aiService, conversations);
  }

  private static Document chunk(String docId, String title, String text) {
    Document d = new Document(text, Map.of("documentId", docId, "documentTitle", title, "versionNumber", 1));
    return d;
  }

  // --- happy path: broader retrieval than /ask ---------------------------------

  @Test
  void synthesizesAcrossDocumentsWithABroaderRetrievalThanAsk() {
    when(indexer.search(eq("NOTAM"), anyInt())).thenReturn(List.of(
        chunk("11111111-1111-1111-1111-111111111111", "Procédure A", "texte A"),
        chunk("22222222-2222-2222-2222-222222222222", "Procédure B", "texte B")));
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("Synthèse : A et B divergent sur le point X.");

    AskResponse res = service.synthesize("NOTAM", "ais1");

    assertThat(res.answer()).contains("divergent");
    assertThat(res.sources()).hasSize(2);

    ArgumentCaptor<Integer> topK = ArgumentCaptor.forClass(Integer.class);
    verify(indexer).search(eq("NOTAM"), topK.capture());
    // The synthesis mode retrieves more than the quick Q&A's top-4 — a bounded constant, not
    // unlimited retrieval.
    assertThat(topK.getValue()).isGreaterThan(4);

    ArgumentCaptor<AiConversation> conv = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(conv.capture());
    assertThat(conv.getValue().getKind()).isEqualTo("SYNTHESIS");
    assertThat(conv.getValue().getContext()).contains("texte A").contains("texte B");
  }

  // --- governance: no excerpts -> explicit refusal, model never called -----------

  @Test
  void noRelevantExcerptsRefusesInsteadOfCallingTheModel() {
    when(indexer.search(anyString(), anyInt())).thenReturn(List.of());

    AskResponse res = service.synthesize("sujet hors périmètre", "ais1");

    assertThat(res.answer()).contains("pas trouvé");
    assertThat(res.sources()).isEmpty();
    verify(chatClient, never()).prompt();
  }
}

package com.navigation.ai.rag;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.AskResponse;
import com.navigation.ai.rag.RagDtos.SourceRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Retrieval-Augmented Generation over the GED (SPEC §8.8 / §16). Governance (SPEC §6.2): answers are
 * grounded in retrieved excerpts, cite their sources, refuse when nothing relevant is found, and
 * every interaction is persisted for traceability. Access is gated by DOCUMENTS:READ at the
 * controller, so users who cannot read documents cannot retrieve their content.
 */
@Slf4j
@Service
public class RagService {

  private static final int TOP_K = 4;

  /**
   * Broader synthesis mode (SPEC §8.8 "synthèse d'informations"): the quick Q&A above is
   * deliberately shallow (top 4 chunks) for latency; synthesizing a topic across potentially
   * several documents needs more material to find patterns/agreements/differences across
   * sources, so it retrieves more chunks — still a bounded constant, not unlimited retrieval.
   */
  private static final int TOP_K_SYNTHESIS = 12;

  private static final String SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Answer the user's question using ONLY the excerpts in the provided context.
      Cite the document titles you relied on. If the context does not contain the answer,
      say you don't have that information in the available documents — do NOT use outside
      knowledge and never invent facts. Reply in the user's language (French by default).
      """;

  private static final String SYNTHESIS_SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Synthesize, in French, what the excerpts below say about the given topic — potentially
      drawn from several documents. Point out notable points, and where sources agree or differ.
      Use ONLY these excerpts — do NOT use outside knowledge and never invent facts. Cite the
      document titles you relied on. If none of the excerpts are actually relevant to the topic,
      say so plainly instead of forcing a synthesis.
      """;

  private final DocumentIndexer indexer;
  private final ChatClient chatClient;
  private final AiService aiService;
  private final AiConversationRepository conversations;

  public RagService(DocumentIndexer indexer, ChatClient.Builder chatClientBuilder,
      AiService aiService, AiConversationRepository conversations) {
    this.indexer = indexer;
    this.chatClient = chatClientBuilder.build();
    this.aiService = aiService;
    this.conversations = conversations;
  }

  @Transactional
  public AskResponse ask(String question, String actor) {
    List<Document> chunks = withoutSuspicious(indexer.search(question, TOP_K));

    if (chunks.isEmpty()) {
      String msg = "Je n'ai pas trouvé d'information pertinente dans les documents disponibles.";
      AiConversation conv = persist("ASK", actor, question, msg, List.of(), null);
      return new AskResponse(conv.getId(), msg, List.of(), aiService.provider(), aiService.model());
    }

    List<SourceRef> sources = collectSources(chunks);
    String context = buildContext(chunks);

    String answer = chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user("Question : " + question + "\n\nContexte :\n" + context)
        .call()
        .content();

    AiConversation conv = persist("ASK", actor, question, answer, sources, context);
    return new AskResponse(conv.getId(), answer, sources, aiService.provider(), aiService.model());
  }

  /**
   * Broader synthesis mode (SPEC §8.8 "synthèse d'informations"): same grounding/citation
   * discipline as {@link #ask}, but retrieves more chunks ({@link #TOP_K_SYNTHESIS}) and asks
   * the model to synthesize patterns across sources rather than answer a single question —
   * bounded, not a free-form cross-document search.
   */
  @Transactional
  public AskResponse synthesize(String topic, String actor) {
    List<Document> chunks = withoutSuspicious(indexer.search(topic, TOP_K_SYNTHESIS));

    if (chunks.isEmpty()) {
      String msg = "Je n'ai pas trouvé d'information pertinente dans les documents disponibles.";
      AiConversation conv = persist("SYNTHESIS", actor, "Synthèse : " + topic, msg, List.of(), null);
      return new AskResponse(conv.getId(), msg, List.of(), aiService.provider(), aiService.model());
    }

    List<SourceRef> sources = collectSources(chunks);
    String context = buildContext(chunks);

    String answer = chatClient.prompt()
        .system(SYNTHESIS_SYSTEM + PromptSafety.RULE)
        .user("Sujet : " + topic + "\n\nExtraits :\n" + context)
        .call()
        .content();

    AiConversation conv = persist("SYNTHESIS", actor, "Synthèse : " + topic, answer, sources, context);
    return new AskResponse(conv.getId(), answer, sources, aiService.provider(), aiService.model());
  }

  /** Réponse fixe quand aucun passage pertinent n'est trouvé (aucun appel au modèle). */
  static final String NOTHING_FOUND =
      "Je n'ai pas trouvé d'information pertinente dans les documents disponibles.";

  /** Événement de la réponse progressive : meta (sources), token (morceau de texte), done, error. */
  @FunctionalInterface
  public interface StreamSink {
    void send(Map<String, Object> event);
  }

  /** Nombre d'échanges précédents relus (mémoire courte : fenêtre de contexte et lenteur CPU). */
  static final int MEMORY_EXCHANGES = 3;

  /** Longueur maximale d'une réponse précédente recopiée dans l'historique. */
  private static final int MEMORY_ANSWER_CHARS = 600;

  /**
   * Réponse progressive (mot par mot) avec mémoire de conversation. Même recherche, même filtrage,
   * même consigne, mêmes sources et même enregistrement que {@link #ask} / {@link #synthesize}.
   *
   * <p>Mémoire : {@code threadId} identifie la conversation (créée si absente). Les
   * {@link #MEMORY_EXCHANGES} derniers échanges du même fil <b>et du même auteur</b> sont relus :
   * <ul>
   *   <li>pour la recherche, la question précédente est jointe à la nouvelle, afin qu'une question
   *       de suivi (« et combien de temps ? ») retrouve le bon document — sans appel supplémentaire
   *       au modèle, trop lent sur CPU ;</li>
   *   <li>pour la réponse, l'historique est fourni au modèle comme données (jamais comme source
   *       citée ni comme instruction).</li>
   * </ul>
   */
  public void stream(String question, boolean synthesis, String actor, UUID threadId,
      StreamSink sink) {
    UUID thread = threadId != null ? threadId : UUID.randomUUID();
    String kind = synthesis ? "SYNTHESIS" : "ASK";
    String stored = synthesis ? "Synthèse : " + question : question;

    List<AiConversation> history = threadId == null ? List.of()
        : new ArrayList<>(conversations.findTop3ByThreadIdAndActorOrderByCreatedAtDesc(threadId, actor));
    java.util.Collections.reverse(history); // plus ancien d'abord

    String searchQuery = question;
    if (!synthesis && !history.isEmpty()) {
      searchQuery = history.get(history.size() - 1).getQuestion() + "\n" + question;
    }
    List<Document> chunks =
        withoutSuspicious(indexer.search(searchQuery, synthesis ? TOP_K_SYNTHESIS : TOP_K));

    if (chunks.isEmpty()) {
      sink.send(Map.of("type", "meta", "sources", List.of(), "threadId", thread.toString(),
          "provider", aiService.provider(), "model", aiService.model()));
      sink.send(Map.of("type", "token", "text", NOTHING_FOUND));
      AiConversation conv = persist(kind, actor, stored, NOTHING_FOUND, List.of(), null, thread);
      sink.send(Map.of("type", "done", "conversationId", conv.getId().toString(),
          "threadId", thread.toString()));
      return;
    }

    List<SourceRef> sources = collectSources(chunks);
    String context = buildContext(chunks);
    sink.send(Map.of("type", "meta", "sources", sources, "threadId", thread.toString(),
        "provider", aiService.provider(), "model", aiService.model()));

    String system = (synthesis ? SYNTHESIS_SYSTEM : SYSTEM) + MEMORY_RULE + PromptSafety.RULE;
    String memory = history.isEmpty() ? ""
        : "Échanges précédents de cette conversation (pour comprendre la question ; ce ne sont pas "
            + "des sources) :\n" + PromptSafety.wrap(formatHistory(history)) + "\n\n";
    String user = synthesis
        ? memory + "Sujet : " + question + "\n\nExtraits :\n" + context
        : memory + "Question : " + question + "\n\nContexte :\n" + context;

    StringBuilder answer = new StringBuilder();
    for (String token : chatClient.prompt().system(system).user(user).stream().content()
        .toIterable()) {
      if (token == null || token.isEmpty()) {
        continue;
      }
      answer.append(token);
      sink.send(Map.of("type", "token", "text", token));
    }
    String recordedContext = memory.isEmpty() ? context : memory + context;
    AiConversation conv =
        persist(kind, actor, stored, answer.toString(), sources, recordedContext, thread);
    List<String> unverified = AnswerChecks.unsupportedNumbers(answer.toString(), context + "\n" + question);
    if (!unverified.isEmpty()) {
      log.warn("Réponse IA {} : chiffres absents des sources {}", conv.getId(), unverified);
    }
    sink.send(Map.of("type", "done", "conversationId", conv.getId().toString(),
        "threadId", thread.toString(), "unverified", unverified));
  }

  private static final String MEMORY_RULE = """

      If previous exchanges of the conversation are given, use them only to understand what the
      new question refers to (for example "and how long does it take?"). Answer from the context
      excerpts and cite only them; never present a previous answer as a source.
      """;

  private static String formatHistory(List<AiConversation> history) {
    StringBuilder sb = new StringBuilder();
    for (AiConversation h : history) {
      String a = h.getAnswer() == null ? "" : h.getAnswer();
      if (a.length() > MEMORY_ANSWER_CHARS) {
        a = a.substring(0, MEMORY_ANSWER_CHARS) + "…";
      }
      sb.append("Q : ").append(h.getQuestion()).append("\nR : ").append(a).append("\n\n");
    }
    return sb.toString().strip();
  }

  /**
   * Écarte du contexte les passages qui ressemblent à une injection de prompt (voir PromptSafety)
   * et les journalise : un document piégé ne peut pas servir de « source » à l'assistant.
   */
  static List<Document> withoutSuspicious(List<Document> chunks) {
    List<Document> kept = new ArrayList<>();
    for (Document c : chunks) {
      if (PromptSafety.looksLikeInjection(DocumentIndexer.passageText(c))) {
        log.warn("Passage écarté (injection de prompt suspectée) : document {} « {} »",
            c.getMetadata().get("documentId"), c.getMetadata().get("documentTitle"));
      } else {
        kept.add(c);
      }
    }
    return kept;
  }

  private static String buildContext(List<Document> chunks) {
    StringBuilder sb = new StringBuilder();
    for (Document c : chunks) {
      Map<String, Object> m = c.getMetadata();
      sb.append("[Source : ").append(m.getOrDefault("documentTitle", "?"))
          .append(" (v").append(m.getOrDefault("versionNumber", "?")).append(")]\n")
          .append(DocumentIndexer.passageText(c)).append("\n\n");
    }
    return PromptSafety.wrap(sb.toString().strip());
  }

  private static List<SourceRef> collectSources(List<Document> chunks) {
    Map<String, SourceRef> byDoc = new LinkedHashMap<>();
    for (Document c : chunks) {
      Map<String, Object> m = c.getMetadata();
      Object id = m.get("documentId");
      if (id == null) {
        continue;
      }
      byDoc.computeIfAbsent(id.toString(), k -> new SourceRef(
          UUID.fromString(k),
          String.valueOf(m.getOrDefault("documentTitle", "")),
          m.get("versionNumber") instanceof Number n ? n.intValue() : null));
    }
    return new ArrayList<>(byDoc.values());
  }

  private AiConversation persist(String kind, String actor, String question, String answer,
      List<SourceRef> sources, String context) {
    return persist(kind, actor, question, answer, sources, context, null);
  }

  private AiConversation persist(String kind, String actor, String question, String answer,
      List<SourceRef> sources, String context, UUID threadId) {
    AiConversation conv = new AiConversation();
    conv.setThreadId(threadId);
    conv.setKind(kind);
    conv.setActor(actor);
    conv.setQuestion(question);
    conv.setAnswer(answer);
    conv.setContext(context);
    conv.setProvider(aiService.provider());
    conv.setModel(aiService.model());
    for (SourceRef s : sources) {
      AiReference ref = new AiReference();
      ref.setConversation(conv);
      ref.setDocumentId(s.documentId());
      ref.setDocumentTitle(s.title());
      ref.setVersionNumber(s.version());
      conv.getReferences().add(ref);
    }
    return conversations.save(conv);
  }
}

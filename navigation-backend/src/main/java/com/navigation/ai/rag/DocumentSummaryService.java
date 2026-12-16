package com.navigation.ai.rag;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.SummaryResponse;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.UUID;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dedicated AI feature (cahier des charges gap, closed 2026-11-03): summarize a single document
 * on demand, instead of only answering free-form questions via the general RAG chat (RagService).
 * Same governance as the RAG assistant (SPEC §6.2): grounded strictly in that one document's own
 * text, trivially "cited" (there is exactly one source — the document being summarized), gated by
 * DOCUMENTS:READ before any text is extracted, and persisted for traceability.
 */
@Service
public class DocumentSummaryService {

  private static final String SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Summarize the document excerpt below in French, as 3 to 6 concise bullet points covering
      only what is actually written. Do NOT invent, infer beyond the text, or add outside
      knowledge. If the excerpt is truncated and something important seems cut off, say so.
      """;

  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final ChatClient chatClient;
  private final AiService aiService;
  private final AiConversationRepository conversations;

  public DocumentSummaryService(DocumentRepository documents, DocumentStorage storage,
      ChatClient.Builder chatClientBuilder, AiService aiService,
      AiConversationRepository conversations) {
    this.documents = documents;
    this.storage = storage;
    this.chatClient = chatClientBuilder.build();
    this.aiService = aiService;
    this.conversations = conversations;
  }

  @Transactional
  public SummaryResponse summarize(UUID documentId, String actor) {
    Document doc = documents.findById(documentId)
        .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));
    DocumentVersion latest = doc.getVersions().stream()
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElseThrow(() -> new NotFoundException("Document has no version: " + documentId));

    var resource = storage.load(latest.getStorageKey());
    TextExtraction.Extracted extracted = TextExtraction.fromResource(resource);
    boolean truncated = extracted.truncated();
    String excerpt = extracted.text();

    String summary = chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(userPrompt(doc.getTitle(), truncated, excerpt))
        .call()
        .content();

    AiConversation conv = record(doc, latest, summary, actor);
    return new SummaryResponse(
        conv.getId(), doc.getId(), doc.getTitle(), summary, truncated,
        aiService.provider(), aiService.model());
  }

  /** Même résumé, affiché mot par mot (NDJSON : meta, token…, done). */
  @Transactional
  public void streamSummary(UUID documentId, String actor, RagService.StreamSink sink) {
    Document doc = documents.findById(documentId)
        .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));
    DocumentVersion latest = doc.getVersions().stream()
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElseThrow(() -> new NotFoundException("Document has no version: " + documentId));
    TextExtraction.Extracted extracted =
        TextExtraction.fromResource(storage.load(latest.getStorageKey()));

    sink.send(java.util.Map.of("type", "meta", "documentId", doc.getId().toString(),
        "documentTitle", doc.getTitle(), "truncated", extracted.truncated(),
        "provider", aiService.provider(), "model", aiService.model()));
    String summary = AiStreams.pipe(chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(userPrompt(doc.getTitle(), extracted.truncated(), extracted.text()))
        .stream()
        .content(), sink);
    AiConversation conv = record(doc, latest, summary, actor);
    sink.send(java.util.Map.of("type", "done", "conversationId", String.valueOf(conv.getId()),
        "unverified", AnswerChecks.unsupportedNumbers(summary, doc.getTitle() + "\n" + extracted.text())));
  }

  private static String userPrompt(String title, boolean truncated, String excerpt) {
    return "Titre du document : " + title + "\n\nTexte"
        + (truncated ? " (tronqué)" : "") + " :\n" + PromptSafety.wrap(excerpt);
  }

  private AiConversation record(Document doc, DocumentVersion latest, String summary,
      String actor) {
    AiConversation conv = new AiConversation();
    conv.setKind("SUMMARY");
    conv.setActor(actor);
    conv.setQuestion("Résumé du document : " + doc.getTitle());
    conv.setAnswer(summary);
    conv.setProvider(aiService.provider());
    conv.setModel(aiService.model());
    AiReference ref = new AiReference();
    ref.setConversation(conv);
    ref.setDocumentId(doc.getId());
    ref.setDocumentTitle(doc.getTitle());
    ref.setVersionNumber(latest.getVersionNumber());
    conv.getReferences().add(ref);
    conversations.save(conv); // nouvelle entité : persistée telle quelle (même instance)
    return conv;
  }
}

package com.navigation.ai.rag;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.ClassificationSuggestion;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.repository.DocumentCategoryRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Classification automatique de contenus (SPEC §8.8): suggests a document category, from the
 * existing admin-managed {@code DocumentCategory} list, based on the document's own text.
 * Advisory only, per the human-in-the-loop governance rule (SPEC §6.2) — the author always
 * accepts or overrides the suggestion on the create/edit form; nothing is ever auto-assigned
 * here or anywhere server-side. Grounded strictly in the document's own extracted text and the
 * real list of active categories (never an invented code); traceable via {@code ai_conversations}.
 */
@Service
public class DocumentClassificationService {

  private static final Pattern CODE_LINE =
      Pattern.compile("(?i)CATEGORIE\\s*:\\s*([A-Za-z0-9_-]+)");
  private static final Pattern RATIONALE_LINE =
      Pattern.compile("(?i)JUSTIFICATION\\s*:\\s*(.+)", Pattern.DOTALL);

  private static final String SYSTEM = """
      You are Navigation's internal assistant for air-navigation support staff.
      Given a document's title and an excerpt of its text, suggest the single most appropriate
      category from the list of valid categories below (format: CODE - name). Answer with
      EXACTLY two lines, in French:
      CATEGORIE: <one of the exact codes from the list, nothing else on this line>
      JUSTIFICATION: <one sentence explaining what in the text justifies this category>
      Never invent a category code that is not in the provided list. If none fit well, pick the
      closest one and say so plainly in the justification. This is only a suggestion — a human
      decides.
      """;

  private final DocumentRepository documents;
  private final DocumentCategoryRepository categories;
  private final DocumentStorage storage;
  private final ChatClient chatClient;
  private final AiService aiService;
  private final AiConversationRepository conversations;

  public DocumentClassificationService(DocumentRepository documents,
      DocumentCategoryRepository categories, DocumentStorage storage,
      ChatClient.Builder chatClientBuilder, AiService aiService,
      AiConversationRepository conversations) {
    this.documents = documents;
    this.categories = categories;
    this.storage = storage;
    this.chatClient = chatClientBuilder.build();
    this.aiService = aiService;
    this.conversations = conversations;
  }

  /** Suggest a category for a not-yet-created document, from the freshly uploaded file. */
  @Transactional
  public ClassificationSuggestion classifyUpload(String title, MultipartFile file, String actor) {
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to read upload", e);
    }
    String filename = file.getOriginalFilename();
    // Carry the filename so Tika's MIME detection can use the extension as a hint, not just
    // content sniffing — matters for formats like .docx that are otherwise just a zip container.
    ByteArrayResource resource = new ByteArrayResource(bytes) {
      @Override
      public String getFilename() {
        return filename;
      }
    };
    TextExtraction.Extracted extracted = TextExtraction.fromResource(resource);
    String label = (title == null || title.isBlank()) ? filename : title;
    return classify(label, extracted, actor);
  }

  /** Suggest (or re-suggest) a category for an existing document, from its latest version. */
  @Transactional
  public ClassificationSuggestion classifyExisting(UUID documentId, String actor) {
    Document doc = documents.findById(documentId)
        .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));

    TextExtraction.Extracted extracted;
    if (doc.getContentText() != null && !doc.getContentText().isBlank()) {
      // Already extracted by DocumentIndexer when this document was (re)indexed — reuse it
      // instead of re-parsing the stored file a second time.
      String text = doc.getContentText();
      boolean truncated = text.length() > TextExtraction.MAX_CHARS;
      extracted = new TextExtraction.Extracted(
          truncated ? text.substring(0, TextExtraction.MAX_CHARS) : text, truncated);
    } else {
      DocumentVersion latest = doc.getVersions().stream()
          .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
          .orElseThrow(() -> new NotFoundException("Document has no version: " + documentId));
      extracted = TextExtraction.fromResource(storage.load(latest.getStorageKey()));
    }
    return classify(doc.getTitle(), extracted, actor);
  }

  private ClassificationSuggestion classify(
      String title, TextExtraction.Extracted extracted, String actor) {
    List<DocumentCategory> active = categories.findAllByActiveTrueOrderByNameAsc();
    String categoryList = active.isEmpty()
        ? "(aucune catégorie active)"
        : active.stream().map(c -> c.getCode() + " - " + c.getName())
            .reduce((a, b) -> a + "\n" + b).orElse("");

    String context = "Titre : " + title + "\n\nCatégories valides :\n" + categoryList
        + "\n\nTexte" + (extracted.truncated() ? " (tronqué)" : "") + " :\n"
        + PromptSafety.wrap(extracted.text());

    String raw = chatClient.prompt()
        .system(SYSTEM + PromptSafety.RULE)
        .user(context)
        .call()
        .content();

    String code = firstGroup(CODE_LINE, raw);
    String rationale = firstGroup(RATIONALE_LINE, raw);
    if (rationale == null) {
      rationale = raw.trim();
    }

    DocumentCategory resolved = code == null ? null : active.stream()
        .filter(c -> c.getCode().equalsIgnoreCase(code))
        .findFirst()
        .orElse(null);

    AiConversation conv = new AiConversation();
    conv.setKind("CLASSIFICATION");
    conv.setActor(actor);
    conv.setQuestion("Suggestion de catégorie pour : " + safeTitle(title));
    conv.setContext(context);
    conv.setAnswer(raw);
    conv.setProvider(aiService.provider());
    conv.setModel(aiService.model());
    conversations.save(conv);

    return new ClassificationSuggestion(
        conv.getId(),
        resolved == null ? null : resolved.getCode(),
        resolved == null ? null : resolved.getName(),
        rationale,
        resolved != null,
        aiService.provider(),
        aiService.model());
  }

  private static String firstGroup(Pattern pattern, String text) {
    Matcher m = pattern.matcher(text);
    return m.find() ? m.group(1).trim() : null;
  }

  /** {@code question} is capped at 2000 chars in the DB; titles/filenames are expected to be
   * short, but defensively bound this label so an unusually long one can never fail the save. */
  private static String safeTitle(String title) {
    String t = title == null ? "(sans titre)" : title;
    return t.length() > 150 ? t.substring(0, 150) + "…" : t;
  }
}

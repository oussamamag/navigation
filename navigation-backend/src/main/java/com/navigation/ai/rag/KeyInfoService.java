package com.navigation.ai.rag;

import com.navigation.ai.rag.RagDtos.KeyInfoResponse;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Extraction d'informations clés d'un document (SPEC §16.1) : références, pistes, horaires,
 * périodes, seuils chiffrés, fréquences — par règles ({@link KeyInfoExtractor}), sur le texte
 * complet de la dernière version. Même gouvernance que les autres fonctions IA : réservée à
 * DOCUMENTS:READ, enregistrée dans ai_conversations avec sa source (document + version).
 */
@Service
@RequiredArgsConstructor
public class KeyInfoService {

  static final String METHOD = "règles";
  static final String METHOD_VERSION = "extraction-v1";

  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final AiConversationRepository conversations;

  @Transactional
  public KeyInfoResponse extract(UUID documentId, String actor) {
    Document doc = documents.findById(documentId)
        .orElseThrow(() -> new NotFoundException("Document not found: " + documentId));
    DocumentVersion latest = doc.getVersions().stream()
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElseThrow(() -> new NotFoundException("Document has no version: " + documentId));

    String text = TextExtraction.fullText(storage.load(latest.getStorageKey()));
    List<KeyInfoExtractor.Item> items = KeyInfoExtractor.extract(text);

    AiConversation conv = new AiConversation();
    conv.setKind("KEY_INFO");
    conv.setActor(actor);
    conv.setQuestion("Informations clés du document : " + doc.getTitle());
    StringBuilder answer = new StringBuilder();
    for (KeyInfoExtractor.Item i : items) {
      answer.append(i.category()).append(" : ").append(i.value()).append('\n');
    }
    String a = answer.toString().strip();
    conv.setAnswer(a.length() > 8000 ? a.substring(0, 8000) : a);
    conv.setProvider(METHOD);
    conv.setModel(METHOD_VERSION);
    AiReference ref = new AiReference();
    ref.setConversation(conv);
    ref.setDocumentId(doc.getId());
    ref.setDocumentTitle(doc.getTitle());
    ref.setVersionNumber(latest.getVersionNumber());
    conv.getReferences().add(ref);
    conversations.save(conv);

    return new KeyInfoResponse(conv.getId(), doc.getId(), doc.getTitle(),
        latest.getVersionNumber(), items, METHOD);
  }
}

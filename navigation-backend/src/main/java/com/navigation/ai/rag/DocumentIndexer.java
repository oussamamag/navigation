package com.navigation.ai.rag;

import com.navigation.documents.domain.DocumentVersion;
import com.navigation.documents.event.DocumentChangedEvent;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.storage.DocumentStorage;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Keeps the vector store in sync with the GED. On a document change (after commit, asynchronously)
 * it extracts text (Tika), chunks it, tags each chunk with source metadata, and embeds it into
 * PGVector; on removal it drops the document's chunks. Failures are logged, never fatal.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentIndexer {

  private final VectorStore vectorStore;
  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final TokenTextSplitter splitter = new TokenTextSplitter();

  /** Task prefixes expected by nomic-embed-text (asymmetric retrieval). */
  static final String DOCUMENT_PREFIX = "search_document: ";
  static final String QUERY_PREFIX = "search_query: ";

  /** The passage text as written in the document, without the embedding task prefix. */
  public static String passageText(Document chunk) {
    String text = chunk.getText() == null ? "" : chunk.getText();
    return text.startsWith(DOCUMENT_PREFIX) ? text.substring(DOCUMENT_PREFIX.length()) : text;
  }

  /** Drop retrieved chunks below this similarity so off-topic questions get no context (→ refusal). */
  @Value("${navigation.ai.rag.similarity-threshold:0.65}")
  private double similarityThreshold;

  @Async
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onDocumentChanged(DocumentChangedEvent event) {
    try {
      if (event.type() == DocumentChangedEvent.Type.REMOVED) {
        remove(event.documentId());
      } else {
        index(event.documentId());
      }
    } catch (RuntimeException e) {
      log.warn("Indexing {} ({}) failed: {}", event.documentId(), event.type(), e.getMessage());
    }
  }

  /** (Re)index a document: replace its existing chunks with fresh ones from the latest version. */
  public void index(UUID documentId) {
    var doc = documents.findById(documentId).orElse(null);
    if (doc == null) {
      return;
    }
    DocumentVersion latest = doc.getVersions().stream()
        .reduce((a, b) -> a.getVersionNumber() >= b.getVersionNumber() ? a : b)
        .orElse(null);
    if (latest == null) {
      return;
    }

    remove(documentId); // idempotent re-index

    var resource = storage.load(latest.getStorageKey());
    List<Document> extracted = new TikaDocumentReader(resource).get();
    Map<String, Object> meta = Map.of(
        "documentId", documentId.toString(),
        "documentTitle", doc.getTitle(),
        "categoryCode", doc.getCategory().getCode(),
        "versionNumber", latest.getVersionNumber());
    extracted.forEach(d -> d.getMetadata().putAll(meta));

    // Reuse this same Tika extraction to feed the GED's full-text search (SPEC §8.6 "recherche
    // avancée") instead of parsing the file a second time — see Document#contentText. The
    // documents table's generated search_vector column recomputes from this on every save.
    String plainText = extracted.stream()
        .map(Document::getText)
        .filter(t -> t != null && !t.isBlank())
        .reduce((a, b) -> a + "\n" + b)
        .orElse(null);
    doc.setContentText(plainText);
    documents.save(doc);

    // nomic-embed-text attend « search_document: » devant un passage et « search_query: » devant
    // une question. Mesuré (tools/ai-eval) : précision@1 de 79 % à 83 %. Spring AI calcule
    // l'embedding sur le texte du passage : le préfixe y est donc inscrit, puis retiré par
    // passageText() avant d'être montré au modèle de réponse.
    List<Document> chunks = splitter.apply(extracted).stream()
        .map(c -> new Document(DOCUMENT_PREFIX + c.getText(), c.getMetadata()))
        .toList();
    if (!chunks.isEmpty()) {
      vectorStore.add(chunks);
      log.info("Indexed document '{}' ({} chunks)", doc.getTitle(), chunks.size());
    }
  }

  public void remove(UUID documentId) {
    var filter = new FilterExpressionBuilder().eq("documentId", documentId.toString()).build();
    vectorStore.delete(filter);
  }

  /**
   * Re-index every document (e.g. for docs uploaded before RAG, or after switching embeddings).
   * Returns the number of documents indexed successfully; failures are logged, not propagated.
   */
  @Transactional
  public int reindexAll() {
    List<UUID> ids = documents.findAll().stream().map(d -> d.getId()).toList();
    int indexed = 0;
    for (UUID id : ids) {
      // Un fichier absent du stockage (ou illisible) ne doit pas bloquer la réindexation des autres
      // documents : l'échec est journalisé avec l'identifiant, puis on continue.
      try {
        index(id);
        indexed++;
      } catch (RuntimeException e) {
        log.warn("Réindexation ignorée pour le document {} : {}", id, e.getMessage());
      }
    }
    return indexed;
  }

  /**
   * Similarity search over the corpus (used by the RAG service), limited to PUBLISHED documents.
   * The filter is applied at query time from the documents table, so a change of validation state
   * (publication, rejection, archival) takes effect immediately, without re-indexing. A draft,
   * rejected or archived procedure is therefore never used as grounding nor cited as a source.
   */
  public List<Document> search(String query, int topK) {
    List<Object> published = documents.findPublishedIds().stream()
        .map(id -> (Object) id.toString())
        .toList();
    if (published.isEmpty()) {
      return List.of(); // aucun document validé → refus, sans appeler le modèle
    }
    return vectorStore.similaritySearch(SearchRequest.builder()
        .query(QUERY_PREFIX + query)
        .topK(topK)
        .similarityThreshold(similarityThreshold)
        .filterExpression(new FilterExpressionBuilder().in("documentId", published).build())
        .build());
  }
}

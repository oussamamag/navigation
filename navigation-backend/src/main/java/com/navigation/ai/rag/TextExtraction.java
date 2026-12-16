package com.navigation.ai.rag;

import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.Resource;

/**
 * Shared Tika text extraction + bounding, used by every AI feature that grounds itself in a
 * whole document's text (summary, classification suggestion) rather than retrieved chunks.
 * Centralized so the "never silently feed an unbounded document into the prompt" rule
 * (SPEC §6.2) is enforced in exactly one place.
 */
final class TextExtraction {

  /** Keeps the prompt within any provider's context window; longer documents get truncated. */
  static final int MAX_CHARS = 12_000;

  private TextExtraction() {}

  record Extracted(String text, boolean truncated) {}

  /** Le texte complet, sans troncature (pour un traitement qui ne passe pas par le LLM). */
  static String fullText(Resource resource) {
    return new TikaDocumentReader(resource).get().stream()
        .map(org.springframework.ai.document.Document::getText)
        .reduce("", (a, b) -> a + "\n" + b);
  }

  static Extracted fromResource(Resource resource) {
    String text = fullText(resource);
    boolean truncated = text.length() > MAX_CHARS;
    return new Extracted(truncated ? text.substring(0, MAX_CHARS) : text, truncated);
  }
}

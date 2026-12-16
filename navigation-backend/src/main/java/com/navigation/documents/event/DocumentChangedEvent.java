package com.navigation.documents.event;

import java.util.UUID;

/**
 * Published when a document's content changes, so the AI module can (re)index or drop its vectors
 * without the documents module depending on AI. Handled after the DB commit.
 */
public record DocumentChangedEvent(UUID documentId, Type type) {

  public enum Type {
    UPSERT,
    REMOVED
  }

  public static DocumentChangedEvent upsert(UUID id) {
    return new DocumentChangedEvent(id, Type.UPSERT);
  }

  public static DocumentChangedEvent removed(UUID id) {
    return new DocumentChangedEvent(id, Type.REMOVED);
  }
}

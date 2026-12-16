package com.navigation.documents.storage;

import java.io.InputStream;
import org.springframework.core.io.Resource;

/**
 * Abstraction over where document binaries live (ADR 0003). The filesystem implementation is used
 * for the MVP; a MinIO implementation can be bound later without touching callers.
 */
public interface DocumentStorage {

  /** Persist a stream and return the opaque storage key to retrieve it later. */
  String store(InputStream content, long size, String contentType);

  /** Load a previously stored object by key. */
  Resource load(String key);

  /** Remove an object; no-op if it is already gone. */
  void delete(String key);
}

package com.navigation.documents.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Stores document binaries on the local filesystem under an opaque UUID key (ADR 0003). Default
 * backend — active unless navigation.storage.type=minio (see MinioDocumentStorage).
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "navigation.storage.type", havingValue = "filesystem", matchIfMissing = true)
public class FilesystemDocumentStorage implements DocumentStorage {

  private final Path base;

  public FilesystemDocumentStorage(@Value("${navigation.storage.path:./data/documents}") String path) {
    this.base = Path.of(path).toAbsolutePath().normalize();
    try {
      Files.createDirectories(base);
      log.info("Document storage directory: {}", base);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot create storage directory: " + base, e);
    }
  }

  @Override
  public String store(InputStream content, long size, String contentType) {
    String key = UUID.randomUUID().toString();
    Path target = resolve(key);
    try (InputStream in = content) {
      Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to store document " + key, e);
    }
    return key;
  }

  @Override
  public Resource load(String key) {
    return new PathResource(resolve(key));
  }

  @Override
  public void delete(String key) {
    try {
      Files.deleteIfExists(resolve(key));
    } catch (IOException e) {
      log.warn("Failed to delete stored object {}: {}", key, e.getMessage());
    }
  }

  /** Guard against path traversal: keys are plain UUIDs and must resolve inside the base dir. */
  private Path resolve(String key) {
    Path resolved = base.resolve(key).normalize();
    if (!resolved.startsWith(base)) {
      throw new IllegalArgumentException("Invalid storage key: " + key);
    }
    return resolved;
  }
}

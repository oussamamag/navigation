package com.navigation.documents.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FilesystemDocumentStorageTest {

  @Test
  void storesLoadsAndDeletes(@TempDir Path dir) throws Exception {
    var storage = new FilesystemDocumentStorage(dir.toString());
    byte[] content = "hello navigation".getBytes(StandardCharsets.UTF_8);

    String key = storage.store(new ByteArrayInputStream(content), content.length, "text/plain");
    assertThat(key).isNotBlank();

    var resource = storage.load(key);
    assertThat(resource.exists()).isTrue();
    assertThat(resource.getContentAsByteArray()).isEqualTo(content);

    storage.delete(key);
    assertThat(storage.load(key).exists()).isFalse();
  }
}

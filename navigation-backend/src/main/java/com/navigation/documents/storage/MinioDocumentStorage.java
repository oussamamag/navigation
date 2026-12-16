package com.navigation.documents.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.InputStream;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Stores document binaries in MinIO/S3 (ADR 0003 upgrade path). Activated by
 * navigation.storage.type=minio; unblocks scaling the backend beyond 1 replica since objects are
 * no longer tied to a single pod's local filesystem PVC.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "navigation.storage.type", havingValue = "minio")
public class MinioDocumentStorage implements DocumentStorage {

  private final MinioClient client;
  private final String bucket;

  public MinioDocumentStorage(
      @Value("${navigation.storage.minio.endpoint:http://localhost:9000}") String endpoint,
      @Value("${navigation.storage.minio.access-key:navigation}") String accessKey,
      @Value("${navigation.storage.minio.secret-key:navigation-minio-secret}") String secretKey,
      @Value("${navigation.storage.minio.bucket:navigation-documents}") String bucket) {
    this.bucket = bucket;
    this.client = MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build();
    ensureBucket();
  }

  private void ensureBucket() {
    try {
      boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
      if (!exists) {
        client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        log.info("Created MinIO bucket: {}", bucket);
      }
    } catch (Exception e) {
      throw new RuntimeException("Cannot reach MinIO bucket " + bucket, e);
    }
  }

  @Override
  public String store(InputStream content, long size, String contentType) {
    String key = UUID.randomUUID().toString();
    try {
      client.putObject(
          PutObjectArgs.builder().bucket(bucket).object(key).stream(content, size, -1).contentType(contentType).build());
    } catch (Exception e) {
      throw new RuntimeException("Failed to store document " + key, e);
    }
    return key;
  }

  @Override
  public Resource load(String key) {
    try {
      return new InputStreamResource(client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build()));
    } catch (Exception e) {
      throw new RuntimeException("Failed to load document " + key, e);
    }
  }

  @Override
  public void delete(String key) {
    try {
      client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
    } catch (Exception e) {
      log.warn("Failed to delete stored object {}: {}", key, e.getMessage());
    }
  }
}

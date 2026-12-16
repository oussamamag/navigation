package com.navigation.documents.service;

import org.springframework.core.io.Resource;

/** A document version ready to stream to the client. */
public record DownloadPayload(Resource resource, String fileName, String contentType, long size) {}

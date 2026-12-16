package com.navigation.documents.service;

import com.navigation.documents.web.AisDtos.DistributeRequest;
import com.navigation.documents.web.AisDtos.DistributionResponse;
import com.navigation.documents.web.AisDtos.InboxItem;
import com.navigation.documents.web.AisDtos.ReceiptStatusResponse;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Targeted AIS distribution and read receipts (SPEC §3.5). */
public interface AisService {

  /** Distribute a document to a set of role / service / user targets. */
  List<DistributionResponse> distribute(UUID documentId, DistributeRequest request, String actor);

  /** All distributions recorded for a document. */
  List<DistributionResponse> listDistributions(UUID documentId);

  /** Documents distributed to the caller, matched by login / role codes / service codes. */
  List<InboxItem> inbox(String login, Collection<String> roleCodes, Collection<String> serviceCodes);

  /** Idempotently mark a document read by the caller; returns the resulting inbox row. */
  InboxItem markRead(UUID documentId, String login);

  /** Who has / hasn't read a document among its expected recipients. */
  ReceiptStatusResponse receiptStatus(UUID documentId);
}

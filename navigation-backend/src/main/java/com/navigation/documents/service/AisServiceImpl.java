package com.navigation.documents.service;

import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentDistribution;
import com.navigation.documents.domain.ReadReceipt;
import com.navigation.documents.repository.DocumentDistributionRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ReadReceiptRepository;
import com.navigation.documents.web.AisDtos.DistributeRequest;
import com.navigation.documents.web.AisDtos.DistributeTarget;
import com.navigation.documents.web.AisDtos.DistributionResponse;
import com.navigation.documents.web.AisDtos.InboxItem;
import com.navigation.documents.web.AisDtos.ReceiptStatusResponse;
import com.navigation.documents.web.AisDtos.RecipientStatus;
import com.navigation.identity.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AisServiceImpl implements AisService {

  private final DocumentRepository documents;
  private final DocumentDistributionRepository distributions;
  private final ReadReceiptRepository receipts;
  private final UserRepository users;

  @Override
  @Transactional
  public List<DistributionResponse> distribute(
      UUID documentId, DistributeRequest request, String actor) {
    Document doc = requireDoc(documentId);
    List<DistributionResponse> created = new ArrayList<>();
    for (DistributeTarget target : request.targets()) {
      String ref = target.targetRef().trim();
      if (ref.isEmpty()) {
        throw new IllegalArgumentException("targetRef must not be blank");
      }
      // Idempotent: skip a target that already exists for this document.
      if (distributions.existsByDocumentIdAndTargetTypeAndTargetRef(
          documentId, target.targetType(), ref)) {
        continue;
      }
      DocumentDistribution d = new DocumentDistribution();
      d.setDocument(doc);
      d.setTargetType(target.targetType());
      d.setTargetRef(ref);
      d.setDistributedBy(actor);
      d.setDistributedAt(Instant.now());
      d.setNote(request.note());
      created.add(toResponse(distributions.save(d)));
    }
    return created;
  }

  @Override
  @Transactional(readOnly = true)
  public List<DistributionResponse> listDistributions(UUID documentId) {
    requireDoc(documentId);
    return distributions.findByDocumentIdOrderByDistributedAtDesc(documentId).stream()
        .map(AisServiceImpl::toResponse).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<InboxItem> inbox(
      String login, Collection<String> roleCodes, Collection<String> serviceCodes) {
    List<UUID> ids = distributions.findDocumentIdsDistributedTo(
        login,
        roleCodes.isEmpty() ? List.of(" ") : roleCodes,
        serviceCodes.isEmpty() ? List.of(" ") : serviceCodes);
    if (ids.isEmpty()) {
      return List.of();
    }
    List<Document> docs = documents.findByIdInOrderByEffectiveDateDescUpdatedAtDesc(ids);
    List<InboxItem> items = new ArrayList<>(docs.size());
    for (Document d : docs) {
      if (!com.navigation.security.rbac.DocumentVisibility.isVisible(d)) {
        continue; // un brouillon distribué n'apparaît pas chez un simple lecteur
      }
      ReadReceipt receipt = receipts.findByDocumentIdAndUserLogin(d.getId(), login).orElse(null);
      items.add(new InboxItem(
          d.getId(), d.getTitle(), d.getCategory().getCode(),
          d.getAisType(), d.getReference(), d.getEffectiveDate(), d.getExpiryDate(),
          d.getRevision(), d.getUpdatedAt(),
          receipt != null, receipt == null ? null : receipt.getReadAt()));
    }
    return items;
  }

  @Override
  @Transactional
  public InboxItem markRead(UUID documentId, String login) {
    Document d = requireDoc(documentId);
    if (!com.navigation.security.rbac.DocumentVisibility.isVisible(d)) {
      throw new NotFoundException("Document not found: " + documentId);
    }
    ReadReceipt receipt = receipts.findByDocumentIdAndUserLogin(documentId, login)
        .orElseGet(() -> {
          ReadReceipt r = new ReadReceipt();
          r.setDocument(d);
          r.setUserLogin(login);
          r.setReadAt(Instant.now());
          return receipts.save(r);
        });
    return new InboxItem(
        d.getId(), d.getTitle(), d.getCategory().getCode(),
        d.getAisType(), d.getReference(), d.getEffectiveDate(), d.getExpiryDate(),
        d.getRevision(), d.getUpdatedAt(), true, receipt.getReadAt());
  }

  @Override
  @Transactional(readOnly = true)
  public ReceiptStatusResponse receiptStatus(UUID documentId) {
    Document doc = requireDoc(documentId);
    List<DocumentDistribution> dist =
        distributions.findByDocumentIdOrderByDistributedAtDesc(documentId);

    // Expand distribution targets into the set of expected recipient logins.
    Set<String> expected = new TreeSet<>();
    List<String> unresolvedServices = new ArrayList<>();
    for (DocumentDistribution d : dist) {
      switch (d.getTargetType()) {
        case USER -> expected.add(d.getTargetRef());
        case ROLE -> expected.addAll(users.findUsernamesByRoleCode(d.getTargetRef()));
        case SERVICE -> unresolvedServices.add(d.getTargetRef());
      }
    }

    // Read receipts by login; include readers even if they are not in the expected set.
    Map<String, Instant> readAt = new LinkedHashMap<>();
    for (ReadReceipt r : receipts.findByDocumentIdOrderByReadAtAsc(documentId)) {
      readAt.put(r.getUserLogin(), r.getReadAt());
    }
    Set<String> everyone = new TreeSet<>(expected);
    everyone.addAll(readAt.keySet());

    List<RecipientStatus> recipients = everyone.stream()
        .map(login -> new RecipientStatus(login, readAt.containsKey(login), readAt.get(login)))
        .sorted(Comparator.comparing(RecipientStatus::userLogin))
        .toList();
    int readCount = (int) recipients.stream().filter(RecipientStatus::read).count();

    return new ReceiptStatusResponse(
        doc.getId(), doc.getTitle(), recipients.size(), readCount,
        recipients, dist.stream().map(AisServiceImpl::toResponse).toList(), unresolvedServices);
  }

  private Document requireDoc(UUID id) {
    return documents.findById(id)
        .orElseThrow(() -> new NotFoundException("Document not found: " + id));
  }

  private static DistributionResponse toResponse(DocumentDistribution d) {
    return new DistributionResponse(
        d.getId(), d.getDocument().getId(), d.getTargetType(), d.getTargetRef(),
        d.getDistributedBy(), d.getDistributedAt(), d.getNote());
  }
}

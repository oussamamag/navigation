package com.navigation.documents.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.documents.domain.AisType;
import com.navigation.documents.domain.DistributionTargetType;
import com.navigation.documents.domain.Document;
import com.navigation.documents.domain.DocumentCategory;
import com.navigation.documents.domain.DocumentDistribution;
import com.navigation.documents.domain.ReadReceipt;
import com.navigation.documents.repository.DocumentDistributionRepository;
import com.navigation.documents.repository.DocumentRepository;
import com.navigation.documents.repository.ReadReceiptRepository;
import com.navigation.documents.web.AisDtos.DistributeRequest;
import com.navigation.documents.web.AisDtos.DistributeTarget;
import com.navigation.identity.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AisServiceImplTest {

  @Mock private DocumentRepository documents;
  @Mock private DocumentDistributionRepository distributions;
  @Mock private ReadReceiptRepository receipts;
  @Mock private UserRepository users;
  @InjectMocks private AisServiceImpl service;

  private final UUID docId = UUID.randomUUID();

  private Document document() {
    Document d = new Document();
    d.setId(docId);
    d.setTitle("AIP GEN 1.1");
    d.setAisType(AisType.AIP);
    DocumentCategory cat = new DocumentCategory();
    cat.setCode("AIP");
    cat.setName("AIP");
    d.setCategory(cat);
    return d;
  }

  // --- happy path -----------------------------------------------------------

  @Test
  void distributeCreatesOneRowPerNewTarget() {
    when(documents.findById(docId)).thenReturn(Optional.of(document()));
    when(distributions.existsByDocumentIdAndTargetTypeAndTargetRef(any(), any(), any()))
        .thenReturn(false);
    when(distributions.save(any(DocumentDistribution.class))).thenAnswer(inv -> {
      DocumentDistribution d = inv.getArgument(0);
      d.setId(UUID.randomUUID());
      return d;
    });

    var request = new DistributeRequest(
        List.of(
            new DistributeTarget(DistributionTargetType.ROLE, "ATC"),
            new DistributeTarget(DistributionTargetType.USER, "jdoe")),
        "please read");

    var created = service.distribute(docId, request, "ais-agent");

    assertThat(created).hasSize(2);
    assertThat(created).allSatisfy(r -> assertThat(r.distributedBy()).isEqualTo("ais-agent"));
    assertThat(created).extracting(r -> r.targetRef()).containsExactly("ATC", "jdoe");
  }

  @Test
  void distributeSkipsExistingTarget() {
    when(documents.findById(docId)).thenReturn(Optional.of(document()));
    when(distributions.existsByDocumentIdAndTargetTypeAndTargetRef(
        docId, DistributionTargetType.ROLE, "ATC")).thenReturn(true);

    var request = new DistributeRequest(
        List.of(new DistributeTarget(DistributionTargetType.ROLE, "ATC")), null);

    var created = service.distribute(docId, request, "ais-agent");

    assertThat(created).isEmpty();
    verify(distributions, never()).save(any());
  }

  @Test
  void markReadIsIdempotentWhenAlreadyRead() {
    Document d = document();
    ReadReceipt existing = new ReadReceipt();
    existing.setDocument(d);
    existing.setUserLogin("jdoe");
    existing.setReadAt(Instant.parse("2026-07-01T10:00:00Z"));
    when(documents.findById(docId)).thenReturn(Optional.of(d));
    when(receipts.findByDocumentIdAndUserLogin(docId, "jdoe")).thenReturn(Optional.of(existing));

    var item = service.markRead(docId, "jdoe");

    assertThat(item.read()).isTrue();
    assertThat(item.readAt()).isEqualTo(Instant.parse("2026-07-01T10:00:00Z"));
    verify(receipts, never()).save(any());
  }

  @Test
  void markReadCreatesReceiptWhenFirstTime() {
    Document d = document();
    when(documents.findById(docId)).thenReturn(Optional.of(d));
    when(receipts.findByDocumentIdAndUserLogin(docId, "jdoe")).thenReturn(Optional.empty());
    when(receipts.save(any(ReadReceipt.class))).thenAnswer(inv -> inv.getArgument(0));

    var item = service.markRead(docId, "jdoe");

    assertThat(item.read()).isTrue();
    assertThat(item.readAt()).isNotNull();
    verify(receipts).save(any(ReadReceipt.class));
  }

  @Test
  void receiptStatusExpandsRoleTargetsAndSplitsReadUnread() {
    Document d = document();
    DocumentDistribution roleDist = new DocumentDistribution();
    roleDist.setDocument(d);
    roleDist.setTargetType(DistributionTargetType.ROLE);
    roleDist.setTargetRef("ATC");
    roleDist.setDistributedBy("ais-agent");
    roleDist.setDistributedAt(Instant.now());
    DocumentDistribution userDist = new DocumentDistribution();
    userDist.setDocument(d);
    userDist.setTargetType(DistributionTargetType.USER);
    userDist.setTargetRef("jdoe");
    userDist.setDistributedBy("ais-agent");
    userDist.setDistributedAt(Instant.now());

    ReadReceipt aliceRead = new ReadReceipt();
    aliceRead.setDocument(d);
    aliceRead.setUserLogin("alice");
    aliceRead.setReadAt(Instant.now());

    when(documents.findById(docId)).thenReturn(Optional.of(d));
    when(distributions.findByDocumentIdOrderByDistributedAtDesc(docId))
        .thenReturn(List.of(roleDist, userDist));
    when(users.findUsernamesByRoleCode("ATC")).thenReturn(List.of("alice", "bob"));
    when(receipts.findByDocumentIdOrderByReadAtAsc(docId)).thenReturn(List.of(aliceRead));

    var status = service.receiptStatus(docId);

    assertThat(status.recipients()).extracting(r -> r.userLogin())
        .containsExactly("alice", "bob", "jdoe");
    assertThat(status.readCount()).isEqualTo(1);
    assertThat(status.expectedCount()).isEqualTo(3);
    assertThat(status.recipients()).filteredOn(r -> r.userLogin().equals("alice"))
        .allSatisfy(r -> assertThat(r.read()).isTrue());
    assertThat(status.recipients()).filteredOn(r -> r.userLogin().equals("bob"))
        .allSatisfy(r -> assertThat(r.read()).isFalse());
  }

  // --- validation failure ---------------------------------------------------

  @Test
  void distributeRejectsBlankTargetRef() {
    when(documents.findById(docId)).thenReturn(Optional.of(document()));

    var request = new DistributeRequest(
        List.of(new DistributeTarget(DistributionTargetType.ROLE, "   ")), null);

    assertThatThrownBy(() -> service.distribute(docId, request, "ais-agent"))
        .isInstanceOf(IllegalArgumentException.class);
    verify(distributions, never()).save(any());
  }

  @Test
  void inboxReturnsEmptyWhenNothingDistributed() {
    when(distributions.findDocumentIdsDistributedTo(eq("jdoe"), any(), any()))
        .thenReturn(List.of());

    var items = service.inbox("jdoe", List.of("ATC"), List.of());

    assertThat(items).isEmpty();
  }
}

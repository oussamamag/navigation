package com.navigation.agents.service;

import com.navigation.agents.domain.Agent;
import com.navigation.agents.domain.Certification;
import com.navigation.agents.domain.CertificationRenewal;
import com.navigation.agents.domain.CertificationType;
import com.navigation.agents.domain.ExpiryStatus;
import com.navigation.agents.domain.MedicalVisit;
import com.navigation.agents.domain.OrgService;
import com.navigation.agents.domain.Training;
import com.navigation.agents.repository.AgentRepository;
import com.navigation.agents.repository.CertificationRenewalRepository;
import com.navigation.agents.repository.CertificationRepository;
import com.navigation.agents.repository.CertificationTypeRepository;
import com.navigation.agents.repository.MedicalVisitRepository;
import com.navigation.agents.repository.OrgServiceRepository;
import com.navigation.agents.repository.TrainingRepository;
import com.navigation.agents.web.AgentDetailResponse;
import com.navigation.agents.web.AgentRequest;
import com.navigation.agents.web.AgentResponse;
import com.navigation.agents.web.CertificationRenewalResponse;
import com.navigation.agents.web.CertificationRequest;
import com.navigation.agents.web.CertificationResponse;
import com.navigation.agents.web.ExpiringCertificationResponse;
import com.navigation.agents.web.MedicalVisitRequest;
import com.navigation.agents.web.MedicalVisitResponse;
import com.navigation.agents.web.TrainingRequest;
import com.navigation.agents.web.TrainingResponse;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.DiffBuilder;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.documents.service.DownloadPayload;
import com.navigation.documents.storage.DocumentStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class AgentServiceImpl implements AgentService {

  private final AgentRepository agents;
  private final CertificationRepository certifications;
  private final OrgServiceRepository services;
  private final CertificationTypeRepository types;
  private final CertificationRenewalRepository renewals;
  private final MedicalVisitRepository medicalVisits;
  private final TrainingRepository trainings;
  private final DocumentStorage storage;
  private final AuditChangeTracker changeTracker;

  @Value("${navigation.certifications.expiry-warning-days:30}")
  private int warningDays;

  // --- Agents ---------------------------------------------------------------

  @Override
  @Transactional(readOnly = true)
  public List<AgentResponse> list() {
    LocalDate today = LocalDate.now();
    return agents.findAll().stream().map(a -> toResponse(a, today)).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public AgentDetailResponse get(UUID id) {
    return toDetail(requireAgent(id), LocalDate.now());
  }

  @Override
  @Transactional
  public AgentDetailResponse create(AgentRequest request) {
    if (agents.existsByMatricule(request.matricule())) {
      throw new ConflictException("Matricule already exists: " + request.matricule());
    }
    Agent agent = new Agent();
    apply(agent, request);
    return toDetail(agents.save(agent), LocalDate.now());
  }

  @Override
  @Transactional
  public AgentDetailResponse update(UUID id, AgentRequest request) {
    Agent agent = requireAgent(id);
    // Before/after field diff for the audit trail (SPEC §9.4) — captured here, not at the HTTP
    // layer, because this is the only point where both the pre-update entity state and the
    // incoming request are in hand. Staged only once the save below actually succeeds.
    List<FieldChange> changes = new DiffBuilder()
        .diff("matricule", agent.getMatricule(), request.matricule())
        .diff("firstName", agent.getFirstName(), request.firstName())
        .diff("lastName", agent.getLastName(), request.lastName())
        .diff("jobFunction", agent.getJobFunction(), request.jobFunction())
        .diff("grade", agent.getGrade(), request.grade())
        .diff("email", agent.getEmail(), request.email())
        .diff("active", agent.isActive(), request.active())
        .diff("serviceCode", agent.getService() == null ? null : agent.getService().getCode(),
            request.serviceCode())
        .build();
    apply(agent, request);
    AgentDetailResponse response = toDetail(agents.save(agent), LocalDate.now());
    changeTracker.stage(changes);
    return response;
  }

  @Override
  @Transactional
  public void delete(UUID id) {
    agents.delete(requireAgent(id));
  }

  // --- Certifications -------------------------------------------------------

  @Override
  @Transactional
  public CertificationResponse addCertification(UUID agentId, CertificationRequest request) {
    Agent agent = requireAgent(agentId);
    Certification cert = new Certification();
    cert.setAgent(agent);
    applyCert(cert, request);
    return toCertResponse(certifications.save(cert), LocalDate.now());
  }

  @Override
  @Transactional
  public CertificationResponse updateCertification(UUID certificationId, CertificationRequest req) {
    Certification cert = certifications.findById(certificationId)
        .orElseThrow(() -> new NotFoundException("Certification not found: " + certificationId));
    LocalDate previousIssue = cert.getIssueDate();
    LocalDate previousExpiry = cert.getExpiryDate();
    applyCert(cert, req);
    if (!Objects.equals(previousIssue, cert.getIssueDate())
        || !Objects.equals(previousExpiry, cert.getExpiryDate())) {
      CertificationRenewal renewal = new CertificationRenewal();
      renewal.setCertification(cert);
      renewal.setPreviousIssueDate(previousIssue);
      renewal.setPreviousExpiryDate(previousExpiry);
      renewal.setNewIssueDate(cert.getIssueDate());
      renewal.setNewExpiryDate(cert.getExpiryDate());
      renewal.setRenewedBy(currentUser());
      renewal.setRenewedAt(Instant.now());
      renewals.save(renewal);
    }
    return toCertResponse(certifications.save(cert), LocalDate.now());
  }

  @Override
  @Transactional
  public void deleteCertification(UUID certificationId) {
    Certification cert = certifications.findById(certificationId)
        .orElseThrow(() -> new NotFoundException("Certification not found: " + certificationId));
    certifications.delete(cert);
  }

  @Override
  @Transactional(readOnly = true)
  public List<ExpiringCertificationResponse> expiring(int days) {
    LocalDate today = LocalDate.now();
    LocalDate cutoff = today.plusDays(days);
    return certifications.findByExpiryDateLessThanEqualOrderByExpiryDateAsc(cutoff).stream()
        .map(c -> {
          Agent a = c.getAgent();
          return new ExpiringCertificationResponse(
              c.getId(), a.getId(), a.getMatricule(),
              a.getFirstName() + " " + a.getLastName(),
              c.getType().getCode(), c.getType().getName(),
              c.getExpiryDate(),
              ExpiryStatus.of(c.getExpiryDate(), today, warningDays));
        })
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<CertificationRenewalResponse> renewals(UUID certificationId) {
    requireCertification(certificationId);
    return renewals.findByCertificationIdOrderByRenewedAtDesc(certificationId).stream()
        .map(r -> new CertificationRenewalResponse(
            r.getId(), r.getPreviousIssueDate(), r.getPreviousExpiryDate(),
            r.getNewIssueDate(), r.getNewExpiryDate(), r.getRenewedBy(), r.getRenewedAt()))
        .toList();
  }

  @Override
  @Transactional
  public CertificationResponse uploadAttachment(UUID certificationId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BadRequestException("Un fichier est requis.");
    }
    Certification cert = requireCertification(certificationId);
    if (cert.getAttachmentStorageKey() != null) {
      storage.delete(cert.getAttachmentStorageKey());
    }
    String key;
    try {
      key = storage.store(file.getInputStream(), file.getSize(), file.getContentType());
    } catch (IOException e) {
      throw new UncheckedIOException("Failed to read upload", e);
    }
    cert.setAttachmentStorageKey(key);
    cert.setAttachmentFileName(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename());
    cert.setAttachmentContentType(file.getContentType());
    cert.setAttachmentSizeBytes(file.getSize());
    return toCertResponse(certifications.save(cert), LocalDate.now());
  }

  @Override
  @Transactional(readOnly = true)
  public DownloadPayload downloadAttachment(UUID certificationId) {
    Certification cert = requireCertification(certificationId);
    if (cert.getAttachmentStorageKey() == null) {
      throw new NotFoundException("No attachment for certification: " + certificationId);
    }
    return new DownloadPayload(
        storage.load(cert.getAttachmentStorageKey()),
        cert.getAttachmentFileName(),
        cert.getAttachmentContentType(),
        cert.getAttachmentSizeBytes());
  }

  // --- Medical visits ---------------------------------------------------------

  @Override
  @Transactional
  public MedicalVisitResponse addMedicalVisit(UUID agentId, MedicalVisitRequest request) {
    Agent agent = requireAgent(agentId);
    MedicalVisit visit = new MedicalVisit();
    visit.setAgent(agent);
    visit.setVisitDate(request.visitDate());
    visit.setExaminer(request.examiner());
    visit.setResult(request.result());
    visit.setRestrictions(request.restrictions());
    visit.setNextDueDate(request.nextDueDate());
    return toMedicalVisitResponse(medicalVisits.save(visit));
  }

  @Override
  @Transactional(readOnly = true)
  public List<MedicalVisitResponse> listMedicalVisits(UUID agentId) {
    requireAgent(agentId);
    return medicalVisits.findByAgentIdOrderByVisitDateDesc(agentId).stream()
        .map(this::toMedicalVisitResponse)
        .toList();
  }

  @Override
  @Transactional
  public void deleteMedicalVisit(UUID visitId) {
    MedicalVisit visit = medicalVisits.findById(visitId)
        .orElseThrow(() -> new NotFoundException("Medical visit not found: " + visitId));
    medicalVisits.delete(visit);
  }

  // --- Trainings ----------------------------------------------------------------

  @Override
  @Transactional
  public TrainingResponse addTraining(UUID agentId, TrainingRequest request) {
    Agent agent = requireAgent(agentId);
    Training training = new Training();
    training.setAgent(agent);
    training.setTitle(request.title());
    training.setProvider(request.provider());
    training.setCompletionDate(request.completionDate());
    training.setDurationHours(request.durationHours());
    training.setOutcome(request.outcome());
    training.setCertificateReference(request.certificateReference());
    return toTrainingResponse(trainings.save(training));
  }

  @Override
  @Transactional(readOnly = true)
  public List<TrainingResponse> listTrainings(UUID agentId) {
    requireAgent(agentId);
    return trainings.findByAgentIdOrderByCompletionDateDesc(agentId).stream()
        .map(this::toTrainingResponse)
        .toList();
  }

  @Override
  @Transactional
  public void deleteTraining(UUID trainingId) {
    Training training = trainings.findById(trainingId)
        .orElseThrow(() -> new NotFoundException("Training not found: " + trainingId));
    trainings.delete(training);
  }

  // --- Mapping / helpers ----------------------------------------------------

  private Agent requireAgent(UUID id) {
    return agents.findById(id).orElseThrow(() -> new NotFoundException("Agent not found: " + id));
  }

  private Certification requireCertification(UUID id) {
    return certifications.findById(id)
        .orElseThrow(() -> new NotFoundException("Certification not found: " + id));
  }

  private static String currentUser() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }

  private void apply(Agent agent, AgentRequest r) {
    agent.setMatricule(r.matricule());
    agent.setFirstName(r.firstName());
    agent.setLastName(r.lastName());
    agent.setJobFunction(r.jobFunction());
    agent.setGrade(r.grade());
    agent.setEmail(r.email());
    agent.setActive(r.active());
    agent.setService(resolveService(r.serviceCode()));
  }

  private void applyCert(Certification cert, CertificationRequest r) {
    if (r.issueDate() != null && r.expiryDate() != null && r.expiryDate().isBefore(r.issueDate())) {
      throw new BadRequestException(
          "La date d'expiration (" + r.expiryDate() + ") ne peut pas précéder la date de délivrance ("
              + r.issueDate() + ").");
    }
    cert.setType(resolveType(r.typeCode()));
    cert.setReference(r.reference());
    cert.setIssueDate(r.issueDate());
    cert.setExpiryDate(r.expiryDate());
    cert.setNotes(r.notes());
  }

  private OrgService resolveService(String code) {
    if (!StringUtils.hasText(code)) {
      return null;
    }
    return services.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown service: " + code));
  }

  private CertificationType resolveType(String code) {
    CertificationType type = types.findByCode(code)
        .orElseThrow(() -> new NotFoundException("Unknown certification type: " + code));
    if (!type.isActive()) {
      // Server-side enforcement of Admin deactivation (SPEC §9.3) — not just hidden in the
      // picker: an inactive type cannot be assigned to a NEW certification, even via direct API
      // call. Existing certifications already pointing at it are unaffected.
      throw new BadRequestException("Certification type is deactivated: " + code);
    }
    return type;
  }

  private AgentResponse toResponse(Agent a, LocalDate today) {
    int expiring = 0;
    int expired = 0;
    for (Certification c : a.getCertifications()) {
      ExpiryStatus s = ExpiryStatus.of(c.getExpiryDate(), today, warningDays);
      if (s == ExpiryStatus.EXPIRING_SOON) {
        expiring++;
      } else if (s == ExpiryStatus.EXPIRED) {
        expired++;
      }
    }
    return new AgentResponse(
        a.getId(), a.getMatricule(), a.getFirstName(), a.getLastName(), a.getJobFunction(),
        a.getGrade(), a.getEmail(), a.isActive(),
        a.getService() == null ? null : a.getService().getCode(),
        a.getService() == null ? null : a.getService().getName(),
        a.getCertifications().size(), expiring, expired);
  }

  private AgentDetailResponse toDetail(Agent a, LocalDate today) {
    List<CertificationResponse> certs = a.getCertifications().stream()
        .map(c -> toCertResponse(c, today))
        .toList();
    return new AgentDetailResponse(
        a.getId(), a.getMatricule(), a.getFirstName(), a.getLastName(), a.getJobFunction(),
        a.getGrade(), a.getEmail(), a.isActive(),
        a.getService() == null ? null : a.getService().getCode(),
        a.getService() == null ? null : a.getService().getName(),
        certs);
  }

  private CertificationResponse toCertResponse(Certification c, LocalDate today) {
    return new CertificationResponse(
        c.getId(), c.getType().getCode(), c.getType().getName(), c.getReference(),
        c.getIssueDate(), c.getExpiryDate(),
        ExpiryStatus.of(c.getExpiryDate(), today, warningDays),
        c.getNotes(),
        c.getAttachmentStorageKey() != null,
        c.getAttachmentFileName());
  }

  private MedicalVisitResponse toMedicalVisitResponse(MedicalVisit v) {
    return new MedicalVisitResponse(
        v.getId(), v.getVisitDate(), v.getExaminer(), v.getResult(),
        v.getRestrictions(), v.getNextDueDate());
  }

  private TrainingResponse toTrainingResponse(Training t) {
    return new TrainingResponse(
        t.getId(), t.getTitle(), t.getProvider(), t.getCompletionDate(),
        t.getDurationHours(), t.getOutcome(), t.getCertificateReference());
  }
}

package com.navigation.agents.service;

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
import com.navigation.documents.service.DownloadPayload;
import java.util.List;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

public interface AgentService {

  List<AgentResponse> list();

  AgentDetailResponse get(UUID id);

  AgentDetailResponse create(AgentRequest request);

  AgentDetailResponse update(UUID id, AgentRequest request);

  void delete(UUID id);

  CertificationResponse addCertification(UUID agentId, CertificationRequest request);

  CertificationResponse updateCertification(UUID certificationId, CertificationRequest request);

  void deleteCertification(UUID certificationId);

  /** Certifications expiring within {@code days} days (or already expired), for the RH overview. */
  List<ExpiringCertificationResponse> expiring(int days);

  /** Renewal history for a certification, most recent first (SPEC §8.5). */
  List<CertificationRenewalResponse> renewals(UUID certificationId);

  /** Attach (or replace) the justificatif for a certification. */
  CertificationResponse uploadAttachment(UUID certificationId, MultipartFile file);

  /** Stream back a certification's attached justificatif. */
  DownloadPayload downloadAttachment(UUID certificationId);

  // --- Medical visits ---------------------------------------------------------

  MedicalVisitResponse addMedicalVisit(UUID agentId, MedicalVisitRequest request);

  List<MedicalVisitResponse> listMedicalVisits(UUID agentId);

  void deleteMedicalVisit(UUID visitId);

  // --- Trainings ----------------------------------------------------------------

  TrainingResponse addTraining(UUID agentId, TrainingRequest request);

  List<TrainingResponse> listTrainings(UUID agentId);

  void deleteTraining(UUID trainingId);
}

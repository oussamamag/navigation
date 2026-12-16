import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AgentDetail,
  AgentPayload,
  AgentRow,
  Certification,
  CertificationPayload,
  CertificationRenewal,
  CertTypeInfo,
  ExpiringCertification,
  MedicalVisit,
  MedicalVisitPayload,
  ServiceInfo,
  Training,
  TrainingPayload,
} from './agents.models';

@Injectable({ providedIn: 'root' })
export class AgentsService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/api/v1`;

  listAgents(): Observable<AgentRow[]> {
    return this.http.get<AgentRow[]>(`${this.api}/agents`);
  }

  getAgent(id: string): Observable<AgentDetail> {
    return this.http.get<AgentDetail>(`${this.api}/agents/${id}`);
  }

  createAgent(payload: AgentPayload): Observable<AgentDetail> {
    return this.http.post<AgentDetail>(`${this.api}/agents`, payload);
  }

  updateAgent(id: string, payload: AgentPayload): Observable<AgentDetail> {
    return this.http.put<AgentDetail>(`${this.api}/agents/${id}`, payload);
  }

  deleteAgent(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/agents/${id}`);
  }

  addCertification(agentId: string, payload: CertificationPayload): Observable<Certification> {
    return this.http.post<Certification>(`${this.api}/agents/${agentId}/certifications`, payload);
  }

  updateCertification(certId: string, payload: CertificationPayload): Observable<Certification> {
    return this.http.put<Certification>(`${this.api}/certifications/${certId}`, payload);
  }

  deleteCertification(certId: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/certifications/${certId}`);
  }

  expiring(days = 30): Observable<ExpiringCertification[]> {
    return this.http.get<ExpiringCertification[]>(`${this.api}/certifications/expiring?days=${days}`);
  }

  listServices(): Observable<ServiceInfo[]> {
    return this.http.get<ServiceInfo[]>(`${this.api}/services`);
  }

  listCertificationTypes(): Observable<CertTypeInfo[]> {
    return this.http.get<CertTypeInfo[]>(`${this.api}/certification-types`);
  }

  renewals(certId: string): Observable<CertificationRenewal[]> {
    return this.http.get<CertificationRenewal[]>(`${this.api}/certifications/${certId}/renewals`);
  }

  uploadAttachment(certId: string, file: File): Observable<Certification> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<Certification>(`${this.api}/certifications/${certId}/attachment`, form);
  }

  /** Fetch the attachment's bytes and trigger a browser download. */
  downloadAttachment(certId: string, fileName: string): Observable<void> {
    return this.http
      .get(`${this.api}/certifications/${certId}/attachment`, { responseType: 'blob' })
      .pipe(
        map((blob) => {
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = fileName;
          document.body.appendChild(a);
          a.click();
          a.remove();
          URL.revokeObjectURL(url);
        }),
      );
  }

  listMedicalVisits(agentId: string): Observable<MedicalVisit[]> {
    return this.http.get<MedicalVisit[]>(`${this.api}/agents/${agentId}/medical-visits`);
  }

  addMedicalVisit(agentId: string, payload: MedicalVisitPayload): Observable<MedicalVisit> {
    return this.http.post<MedicalVisit>(`${this.api}/agents/${agentId}/medical-visits`, payload);
  }

  deleteMedicalVisit(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/medical-visits/${id}`);
  }

  listTrainings(agentId: string): Observable<Training[]> {
    return this.http.get<Training[]>(`${this.api}/agents/${agentId}/trainings`);
  }

  addTraining(agentId: string, payload: TrainingPayload): Observable<Training> {
    return this.http.post<Training>(`${this.api}/agents/${agentId}/trainings`, payload);
  }

  deleteTraining(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/trainings/${id}`);
  }
}

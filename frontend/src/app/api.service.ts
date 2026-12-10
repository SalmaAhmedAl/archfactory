import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, timeout } from 'rxjs';

export interface ReviewItem {
  itemId: string;
  title: string;
  score: number;
  comment: string;
}

export interface ReviewView {
  id: string;
  title: string;
  status: string;
  overallScore: number;
  summary: string;
  items: ReviewItem[];
  modelName: string;
  checklistId: string;
  createdBy: string;
  createdAt: string;
}

export interface UiComponentModel {
  id: string;
  type: 'kpiCard' | 'table' | 'barChart' | 'pieChart' | 'filter' | 'form' | 'textBlock';
  title: string;
  bind?: string;
  props?: Record<string, unknown>;
}

export interface UiSpec {
  title: string;
  description?: string;
  layout: 'stack' | 'grid' | 'split';
  components: UiComponentModel[];
}

export interface SpecView {
  id: string;
  lineageId: string;
  version: number;
  prompt: string;
  spec: UiSpec;
  status: string;
  modelName: string;
  createdBy: string;
  createdAt: string;
}

export interface StepView {
  name: string;
  status: string;
  detail: string;
  at: string;
}

export interface FactoryRun {
  id: string;
  workItemId: string;
  workItemTitle: string;
  status: string;
  planMarkdown: string | null;
  codeStub: string | null;
  adrDraft: string | null;
  mrUrl: string | null;
  mrLabel: string | null;
  branchName: string | null;
  steps: StepView[];
  modelName: string;
  createdBy: string;
  errorMessage: string | null;
  linkedReviewId: string | null;
  createdAt: string;
}

export interface WorkItem {
  id: string;
  title: string;
  description: string;
  acceptanceCriteria: string[];
}

export interface AuditEvent {
  id: number;
  timestamp: string;
  actor: string;
  actionType: string;
  module: string;
  targetId: string | null;
  modelName: string | null;
  inputSha256: string | null;
  outputSha256: string | null;
  status: string;
}

export interface ApprovalView {
  id: string;
  targetType: string;
  targetId: string;
  decision: string;
  reviewerName: string;
  comment: string | null;
  resultingStatus: string;
  note: string;
  createdAt: string;
}

const MODEL_TIMEOUT_MS = 300_000;

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  readonly actor = signal(readActor());

  setActor(value: string): void {
    const next = value.trim() || 'demo.architect';
    this.actor.set(next);
    localStorage.setItem('archfactory.actor', next);
  }

  sampleAdr(): Observable<{ filename: string; markdown: string }> {
    return this.http.get<{ filename: string; markdown: string }>('/api/samples/adr');
  }

  createReview(markdown: string): Observable<ReviewView> {
    return this.http.post<ReviewView>('/api/reviews', { markdown }, this.options()).pipe(timeout(MODEL_TIMEOUT_MS));
  }

  reviews(): Observable<ReviewView[]> {
    return this.http.get<ReviewView[]>('/api/reviews');
  }

  review(id: string): Observable<ReviewView> {
    return this.http.get<ReviewView>(`/api/reviews/${id}`);
  }

  createSpec(description: string): Observable<SpecView> {
    return this.http.post<SpecView>('/api/genui/specs', { description }, this.options()).pipe(timeout(MODEL_TIMEOUT_MS));
  }

  refineSpec(id: string, instruction: string): Observable<SpecView> {
    return this.http
      .post<SpecView>(`/api/genui/specs/${id}/refine`, { instruction }, this.options())
      .pipe(timeout(MODEL_TIMEOUT_MS));
  }

  specVersions(id: string): Observable<SpecView[]> {
    return this.http.get<SpecView[]>(`/api/genui/specs/${id}/versions`);
  }

  workItems(): Observable<WorkItem[]> {
    return this.http.get<WorkItem[]>('/api/factory/work-items');
  }

  startRun(workItemId: string): Observable<FactoryRun> {
    return this.http.post<FactoryRun>('/api/factory/runs', { workItemId }, this.options());
  }

  run(id: string): Observable<FactoryRun> {
    return this.http.get<FactoryRun>(`/api/factory/runs/${id}`);
  }

  runs(): Observable<FactoryRun[]> {
    return this.http.get<FactoryRun[]>('/api/factory/runs');
  }

  submitRunToReview(id: string): Observable<ReviewView> {
    return this.http
      .post<ReviewView>(`/api/factory/runs/${id}/submit-review`, {}, this.options())
      .pipe(timeout(MODEL_TIMEOUT_MS));
  }

  audit(module?: string): Observable<AuditEvent[]> {
    const params = module ? { params: { module } } : {};
    return this.http.get<AuditEvent[]>('/api/audit', params);
  }

  decide(
    type: 'REVIEW' | 'GENUI_SPEC' | 'FACTORY_RUN',
    id: string,
    decision: 'APPROVE' | 'REJECT',
    reviewerName: string,
    comment: string,
  ): Observable<ApprovalView> {
    return this.http.post<ApprovalView>(
      `/api/approvals/${type}/${id}`,
      { decision, reviewerName, comment },
      this.options(),
    );
  }

  private options(): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ 'X-Archfactory-Actor': this.actor() }) };
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as { message?: string } | null;
    if (body && typeof body.message === 'string' && body.message.length > 0) {
      return body.message;
    }
    if (error.status === 0) {
      return 'Cannot reach the ArchFactory API. Start the backend on port 8080.';
    }
  }
  return 'The request failed. If a model call was in progress, check that Ollama is running and the model is pulled.';
}

function readActor(): string {
  return localStorage.getItem('archfactory.actor') ?? 'demo.architect';
}

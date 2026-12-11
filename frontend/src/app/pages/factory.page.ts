import { Component, OnDestroy, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subscription, switchMap, takeWhile, timer } from 'rxjs';
import { ApiService, FactoryRun, ReviewView, WorkItem, errorMessage } from '../api.service';
import { ApprovalBar } from '../approval.bar';

@Component({
  selector: 'app-factory-page',
  imports: [RouterLink, ApprovalBar],
  template: `
    <section class="page-head">
      <h1>Software factory</h1>
      <p>Work items come from mocked Azure DevOps data. The merge request is simulated, stays a draft, and is never merged.</p>
    </section>
    <section class="panel">
      <label>
        Work item
        <select [value]="workItemId()" (change)="onWorkItem($event)">
          @for (item of items(); track item.id) {
            <option [value]="item.id">{{ item.id }} — {{ item.title }}</option>
          }
        </select>
      </label>
      @if (selected(); as item) {
        <p>{{ item.description }}</p>
        <ul>
          @for (criterion of item.acceptanceCriteria; track criterion) {
            <li>{{ criterion }}</li>
          }
        </ul>
      }
      <button type="button" (click)="start()" [disabled]="busy() || !workItemId()">Start factory run</button>
      <button type="button" class="secondary" (click)="startAutomated()" [disabled]="busy() || !workItemId()">Run full automated pipeline</button>
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </section>
    @if (run(); as current) {
      <section class="panel">
        <header class="score-head">
          <div>
            <h2>{{ current.workItemTitle }}</h2>
            <p>{{ current.workItemId }} · {{ current.status }}</p>
          </div>
        </header>
        <ol class="steps">
          @for (step of current.steps; track step.name + step.at) {
            <li [class.failed]="step.status === 'FAILED'">
              <strong>{{ step.name }}</strong>
              <span>{{ step.status }}</span>
              <p>{{ step.detail }}</p>
            </li>
          } @empty {
            <li>Waiting for the first step.</li>
          }
        </ol>
        @if (current.errorMessage) {
          <p class="error">{{ current.errorMessage }}</p>
        }
        @if (current.mrUrl) {
          <p class="mr">{{ current.mrLabel }}<br /><code>{{ current.mrUrl }}</code></p>
        }
        @if (current.automated || current.latencyMs != null || current.adrScore != null) {
          <h3>Run metrics</h3>
          <ul class="plain">
            <li><span>Provider / model</span><span>{{ current.providerId || 'local' }} · {{ current.modelName }}</span></li>
            <li><span>Latency</span><span>{{ current.latencyMs ?? '—' }} ms</span></li>
            <li><span>Tokens</span><span>{{ current.totalTokens ?? '—' }} {{ current.tokensEstimated ? '(estimated)' : '' }}</span></li>
            <li><span>ADR score</span><span>{{ current.adrScore ?? '—' }}</span></li>
            <li><span>Schema</span><span>{{ current.schemaValid == null ? '—' : (current.schemaValid ? 'pass' : 'fail') }}</span></li>
            <li><span>Router</span><span>{{ current.routingMode || 'default' }}</span></li>
          </ul>
          @if (current.routingRationale) {
            <p class="note">{{ current.routingRationale }}</p>
          }
        }
      </section>
      @if (current.planMarkdown) {
        <section class="panel">
          <h2>Implementation plan</h2>
          <pre>{{ current.planMarkdown }}</pre>
        </section>
      }
      @if (current.codeStub) {
        <section class="panel">
          <h2>Code stub</h2>
          <pre>{{ current.codeStub }}</pre>
        </section>
      }
      @if (current.adrDraft) {
        <section class="panel">
          <h2>ADR draft</h2>
          <pre>{{ current.adrDraft }}</pre>
          <button type="button" (click)="sendToReview()" [disabled]="reviewBusy() || !!current.linkedReviewId">
            Send ADR draft to review
          </button>
          @if (current.linkedReviewId) {
            <p class="note">Linked review <a [routerLink]="['/review']" [queryParams]="{ id: current.linkedReviewId }">{{ current.linkedReviewId }}</a></p>
            @if (linkedReview(); as review) {
              <p>Score {{ review.overallScore }} · {{ review.summary }}</p>
              <ul class="plain">
                @for (item of review.items; track item.itemId) {
                  <li><span>{{ item.title }}</span><span>{{ item.score }}</span></li>
                }
              </ul>
            }
          }
        </section>
      }
      <app-approval type="FACTORY_RUN" [targetId]="current.id" [status]="current.status" (decided)="onDecided($event)" />
    }
  `,
})
export class FactoryPage implements OnDestroy {
  private readonly api = inject(ApiService);
  private poll?: Subscription;
  protected readonly items = signal<WorkItem[]>([]);
  protected readonly workItemId = signal('');
  protected readonly run = signal<FactoryRun | null>(null);
  protected readonly busy = signal(false);
  protected readonly reviewBusy = signal(false);
  protected readonly error = signal('');
  protected readonly linkedReview = signal<ReviewView | null>(null);

  constructor() {
    this.api.workItems().subscribe({
      next: (items) => {
        this.items.set(items);
        if (items.length > 0 && !this.workItemId()) {
          this.workItemId.set(items[0].id);
        }
      },
      error: (err: unknown) => this.error.set(errorMessage(err)),
    });
  }

  ngOnDestroy(): void {
    this.poll?.unsubscribe();
  }

  protected selected(): WorkItem | undefined {
    return this.items().find((item) => item.id === this.workItemId());
  }

  protected onWorkItem(event: Event): void {
    this.workItemId.set((event.target as HTMLSelectElement).value);
  }

  protected start(): void {
    this.launch(false);
  }

  protected startAutomated(): void {
    this.launch(true);
  }

  private launch(automated: boolean): void {
    this.busy.set(true);
    this.error.set('');
    this.linkedReview.set(null);
    const request = automated
      ? this.api.startAutomatedRun(this.workItemId(), 'auto')
      : this.api.startRun(this.workItemId());
    request.subscribe({
      next: (run) => {
        this.run.set(run);
        this.watch(run.id);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected sendToReview(): void {
    const current = this.run();
    if (!current) {
      return;
    }
    this.reviewBusy.set(true);
    this.error.set('');
    this.api.submitRunToReview(current.id).subscribe({
      next: (review) => {
        this.reviewBusy.set(false);
        this.run.set({ ...current, linkedReviewId: review.id, adrScore: review.overallScore, schemaValid: true });
        this.linkedReview.set(review);
      },
      error: (err: unknown) => {
        this.reviewBusy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected onDecided(status: string): void {
    const current = this.run();
    if (current) {
      this.run.set({ ...current, status });
    }
  }

  private watch(id: string): void {
    this.poll?.unsubscribe();
    this.poll = timer(0, 2000)
      .pipe(
        switchMap(() => this.api.run(id)),
        takeWhile((run) => run.status === 'RUNNING', true),
      )
      .subscribe({
        next: (run) => {
          this.run.set(run);
          this.busy.set(run.status === 'RUNNING');
          this.loadReview(run.linkedReviewId);
        },
        error: (err: unknown) => {
          this.busy.set(false);
          this.error.set(errorMessage(err));
        },
      });
  }

  private loadReview(id: string | null): void {
    if (!id || this.linkedReview()?.id === id) {
      return;
    }
    this.api.review(id).subscribe({
      next: (review) => this.linkedReview.set(review),
      error: () => this.linkedReview.set(null),
    });
  }
}

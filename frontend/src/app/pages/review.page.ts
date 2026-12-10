import { Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { ApiService, ReviewView, errorMessage } from '../api.service';
import { ApprovalBar } from '../approval.bar';

@Component({
  selector: 'app-review-page',
  imports: [ApprovalBar],
  template: `
    <section class="page-head">
      <h1>ADR review</h1>
      <p>The checklist is a temporary placeholder. Reviews stay pending until a named reviewer approves or rejects them.</p>
    </section>
    <div class="split-page">
      <section class="panel">
        <div class="row">
          <button type="button" class="secondary" (click)="loadSample()" [disabled]="busy()">Load sample ADR</button>
          <button type="button" (click)="score()" [disabled]="busy()">Score with local model</button>
        </div>
        <textarea rows="18" [value]="markdown()" (input)="onMarkdown($event)" placeholder="Paste an ADR in markdown"></textarea>
        @if (error()) {
          <p class="error">{{ error() }}</p>
        }
        @if (busy()) {
          <p class="note">Scoring on the local model. This can take a minute.</p>
        }
      </section>
      <section class="panel">
        @if (current(); as review) {
          <header class="score-head">
            <div>
              <h2>{{ review.title }}</h2>
              <p>{{ review.summary }}</p>
            </div>
            <div class="overall">
              <strong>{{ review.overallScore }}</strong>
              <span>out of 5 · {{ review.status }}</span>
            </div>
          </header>
          <ul class="scores">
            @for (item of review.items; track item.itemId) {
              <li>
                <div class="score-label">
                  <strong>{{ item.title }}</strong>
                  <span>{{ item.score }}/5</span>
                </div>
                <div class="meter"><i [style.width.%]="item.score * 20"></i></div>
                <p>{{ item.comment }}</p>
              </li>
            }
          </ul>
          <app-approval
            type="REVIEW"
            [targetId]="review.id"
            [status]="review.status"
            (decided)="onDecided($event)"
          />
        } @else {
          <p class="quiet">Load the sample payment-cache ADR. Its security section is deferred and its non-functional requirements have no numbers.</p>
        }
      </section>
    </div>
    @if (history().length > 0) {
      <section class="panel">
        <h2>Previous reviews</h2>
        <ul class="plain">
          @for (review of history(); track review.id) {
            <li>
              <button type="button" class="linkish" (click)="open(review)">{{ review.title }}</button>
              <span>{{ review.overallScore }} · {{ review.status }}</span>
            </li>
          }
        </ul>
      </section>
    }
  `,
})
export class ReviewPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  protected readonly markdown = signal('');
  protected readonly current = signal<ReviewView | null>(null);
  protected readonly history = signal<ReviewView[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  ngOnInit(): void {
    this.refresh();
    const id = this.route.snapshot.queryParamMap.get('id');
    if (id) {
      this.api.review(id).subscribe({
        next: (review) => this.current.set(review),
        error: (err: unknown) => this.error.set(errorMessage(err)),
      });
    }
  }

  protected onMarkdown(event: Event): void {
    this.markdown.set((event.target as HTMLTextAreaElement).value);
  }

  protected loadSample(): void {
    this.error.set('');
    this.api.sampleAdr().subscribe({
      next: (sample) => this.markdown.set(sample.markdown),
      error: (err: unknown) => this.error.set(errorMessage(err)),
    });
  }

  protected score(): void {
    const markdown = this.markdown().trim();
    if (!markdown) {
      this.error.set('Paste an ADR or load the sample first.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.createReview(markdown).subscribe({
      next: (review) => {
        this.busy.set(false);
        this.current.set(review);
        this.refresh();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected open(review: ReviewView): void {
    this.current.set(review);
  }

  protected onDecided(status: string): void {
    const current = this.current();
    if (!current) {
      return;
    }
    this.current.set({ ...current, status });
    this.refresh();
  }

  private refresh(): void {
    this.api.reviews().subscribe({
      next: (rows) => this.history.set(rows),
      error: () => this.history.set([]),
    });
  }
}

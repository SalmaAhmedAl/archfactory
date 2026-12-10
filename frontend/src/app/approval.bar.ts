import { Component, inject, input, output, signal } from '@angular/core';
import { ApiService, errorMessage } from './api.service';

@Component({
  selector: 'app-approval',
  template: `
    <section class="approval">
      <header>
        <h3>Human decision</h3>
        <p>Nothing is finalized until you approve or reject it. This does not merge or deploy.</p>
      </header>
      @if (status() === 'PENDING_APPROVAL') {
        <label>
          Reviewer
          <input [value]="reviewer()" (input)="onReviewer($event)" />
        </label>
        <label>
          Comment
          <textarea rows="2" [value]="comment()" (input)="onComment($event)"></textarea>
        </label>
        <div class="row">
          <button type="button" (click)="send('APPROVE')" [disabled]="busy()">Approve</button>
          <button type="button" class="secondary" (click)="send('REJECT')" [disabled]="busy()">Reject</button>
        </div>
      } @else {
        <p class="status-line">Current status: <strong>{{ status() }}</strong>. A finalized item is not changed here.</p>
      }
      @if (note()) {
        <p class="note">{{ note() }}</p>
      }
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </section>
  `,
})
export class ApprovalBar {
  private readonly api = inject(ApiService);
  readonly type = input.required<'REVIEW' | 'GENUI_SPEC' | 'FACTORY_RUN'>();
  readonly targetId = input.required<string>();
  readonly status = input.required<string>();
  readonly decided = output<string>();

  protected readonly reviewer = signal(this.api.actor());
  protected readonly comment = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly note = signal('');

  protected onReviewer(event: Event): void {
    this.reviewer.set((event.target as HTMLInputElement).value);
  }

  protected onComment(event: Event): void {
    this.comment.set((event.target as HTMLTextAreaElement).value);
  }

  protected send(decision: 'APPROVE' | 'REJECT'): void {
    const reviewer = this.reviewer().trim();
    if (!reviewer) {
      this.error.set('Enter the reviewer name. Approval has to name a human.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.decide(this.type(), this.targetId(), decision, reviewer, this.comment()).subscribe({
      next: (view) => {
        this.busy.set(false);
        this.note.set(view.note);
        this.decided.emit(view.resultingStatus);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }
}

import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ApiService, AuditEvent, errorMessage } from '../api.service';

@Component({
  selector: 'app-audit-page',
  imports: [DatePipe],
  template: `
    <section class="page-head">
      <h1>Audit log</h1>
      <p>Append-only. Each row stores SHA-256 hashes of the model input and output, not the prompt text.</p>
    </section>
    <section class="panel">
      <div class="row">
        <label>
          Module
          <select [value]="module()" (change)="onModule($event)">
            <option value="">All</option>
            <option value="review">review</option>
            <option value="genui">genui</option>
            <option value="factory">factory</option>
            <option value="approval">approval</option>
          </select>
        </label>
        <button type="button" class="secondary" (click)="load()">Refresh</button>
      </div>
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Time (UTC)</th>
              <th>Actor</th>
              <th>Action</th>
              <th>Module</th>
              <th>Target</th>
              <th>Model</th>
              <th>Input hash</th>
              <th>Output hash</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            @for (event of events(); track event.id) {
              <tr>
                <td>{{ event.timestamp | date: 'yyyy-MM-dd HH:mm:ss' : 'UTC' }}</td>
                <td>{{ event.actor }}</td>
                <td>{{ event.actionType }}</td>
                <td>{{ event.module }}</td>
                <td class="mono">{{ event.targetId }}</td>
                <td>{{ event.modelName }}</td>
                <td class="mono">{{ short(event.inputSha256) }}</td>
                <td class="mono">{{ short(event.outputSha256) }}</td>
                <td>{{ event.status }}</td>
              </tr>
            } @empty {
              <tr><td colspan="9">No audit events yet. Run a review, a screen, or a factory loop.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>
  `,
})
export class AuditPage {
  private readonly api = inject(ApiService);
  protected readonly events = signal<AuditEvent[]>([]);
  protected readonly module = signal('');
  protected readonly error = signal('');

  constructor() {
    this.load();
  }

  protected onModule(event: Event): void {
    this.module.set((event.target as HTMLSelectElement).value);
    this.load();
  }

  protected load(): void {
    this.api.audit(this.module() || undefined).subscribe({
      next: (rows) => {
        this.error.set('');
        this.events.set(rows);
      },
      error: (err: unknown) => this.error.set(errorMessage(err)),
    });
  }

  protected short(hash: string | null): string {
    if (!hash) {
      return '';
    }
    return hash.slice(0, 12) + '…';
  }
}

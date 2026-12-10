import { Component, inject, signal } from '@angular/core';
import { JsonPipe } from '@angular/common';
import { ApiService, SpecView, errorMessage } from '../api.service';
import { ApprovalBar } from '../approval.bar';
import { SpecRenderer } from '../genui/spec-renderer';

const EXAMPLE =
  'A dashboard of ADR review scores per team with a status filter and a table of pending board decisions';

@Component({
  selector: 'app-genui-page',
  imports: [JsonPipe, ApprovalBar, SpecRenderer],
  template: `
    <section class="page-head">
      <h1>Generative UI</h1>
      <p>Describe a screen. ArchFactory asks the local model for a JSON spec, checks it, and renders only the allow-listed components.</p>
    </section>
    <section class="panel">
      <textarea rows="4" [value]="description()" (input)="onDescription($event)" [placeholder]="example"></textarea>
      <div class="row">
        <button type="button" (click)="generate()" [disabled]="busy()">Generate screen</button>
        <button type="button" class="secondary" (click)="useExample()">Use the demo sentence</button>
      </div>
      @if (busy()) {
        <p class="note">Asking the local model for a UI spec. Invalid JSON is sent back for up to two retries.</p>
      }
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </section>
    @if (current(); as spec) {
      <div class="spec-stage">
        <app-spec-renderer [spec]="spec.spec" />
        <section class="panel json-panel">
          <h2>Spec JSON · v{{ spec.version }}</h2>
          <pre>{{ spec.spec | json }}</pre>
        </section>
      </div>
      <section class="panel">
        <h2>Refine</h2>
        <textarea rows="3" [value]="instruction()" (input)="onInstruction($event)" placeholder="Add a pie chart of decision status"></textarea>
        <button type="button" (click)="refine()" [disabled]="busy()">Update spec</button>
        @if (versions().length > 1) {
          <div class="row versions">
            @for (version of versions(); track version.id) {
              <button type="button" class="secondary" [class.active-version]="version.id === spec.id" (click)="select(version)">
                v{{ version.version }} · {{ version.status }}
              </button>
            }
          </div>
        }
        <app-approval type="GENUI_SPEC" [targetId]="spec.id" [status]="spec.status" (decided)="onDecided($event)" />
      </section>
    }
  `,
})
export class GenUiPage {
  private readonly api = inject(ApiService);
  protected readonly example = EXAMPLE;
  protected readonly description = signal(EXAMPLE);
  protected readonly instruction = signal('');
  protected readonly current = signal<SpecView | null>(null);
  protected readonly versions = signal<SpecView[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected onDescription(event: Event): void {
    this.description.set((event.target as HTMLTextAreaElement).value);
  }

  protected onInstruction(event: Event): void {
    this.instruction.set((event.target as HTMLTextAreaElement).value);
  }

  protected useExample(): void {
    this.description.set(EXAMPLE);
  }

  protected generate(): void {
    const description = this.description().trim();
    if (!description) {
      this.error.set('Describe the screen first.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.createSpec(description).subscribe({
      next: (spec) => {
        this.busy.set(false);
        this.current.set(spec);
        this.loadVersions(spec.id);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected refine(): void {
    const current = this.current();
    const instruction = this.instruction().trim();
    if (!current || !instruction) {
      this.error.set('Write a refine instruction for the current spec.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.refineSpec(current.id, instruction).subscribe({
      next: (spec) => {
        this.busy.set(false);
        this.current.set(spec);
        this.instruction.set('');
        this.loadVersions(spec.id);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected select(spec: SpecView): void {
    this.current.set(spec);
  }

  protected onDecided(status: string): void {
    const current = this.current();
    if (!current) {
      return;
    }
    const next = { ...current, status };
    this.current.set(next);
    this.versions.update((rows) => rows.map((row) => (row.id === next.id ? next : row)));
  }

  private loadVersions(id: string): void {
    this.api.specVersions(id).subscribe({
      next: (rows) => this.versions.set(rows),
      error: () => this.versions.set([]),
    });
  }
}

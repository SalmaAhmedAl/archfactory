import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  ApiService,
  BenchmarkResultRow,
  BenchmarkRunView,
  ProviderView,
  RoutingView,
  TrendPoint,
  errorMessage,
} from '../api.service';
import { SpecRenderer } from '../genui/spec-renderer';
import { benchmarkComparisonSpec, qualityTrendSpec } from '../benchmark/benchmark-spec';

@Component({
  selector: 'app-benchmark-page',
  imports: [RouterLink, SpecRenderer],
  template: `
    <section class="page-head">
      <h1>Benchmark</h1>
      <p>
        Compare approved models on the same ADR task. ArchFactory records its own factory runs on this board.
        External providers stay off unless an operator turns on the approval flag.
      </p>
    </section>
    @if (routing(); as route) {
      <section class="panel">
        <h2>Adaptive router</h2>
        <p>Mode <strong>{{ route.routingMode }}</strong>. Active model <strong>{{ route.activeModel }}</strong> ({{ route.activeProviderId }}).</p>
        <p class="note">{{ route.rationale }}</p>
        <p class="note">Auto recommendation: {{ route.autoModel }} — {{ route.autoRationale }}</p>
      </section>
    }
    <section class="panel">
      <h2>New comparison</h2>
      <p>Pick at least two configured models. Dry-run uses a deterministic fixture and does not call Ollama.</p>
      <div class="row">
        @for (provider of providers(); track provider.id) {
          <label class="check">
            <input type="checkbox" [checked]="selected().includes(provider.id)" (change)="toggle(provider.id)" />
            {{ provider.id }} · {{ provider.model }} {{ provider.selectable ? '' : '(not selectable)' }}
          </label>
        }
      </div>
      <label class="check">
        <input type="checkbox" [checked]="dryRun()" (change)="dryRun.set(!dryRun())" />
        Dry-run (no live model)
      </label>
      <button type="button" (click)="launch()" [disabled]="busy() || selected().length < 2">Run benchmark</button>
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </section>
    @if (comparison(); as spec) {
      <app-spec-renderer [spec]="spec" />
    }
    @if (trendSpec(); as spec) {
      <app-spec-renderer [spec]="spec" />
    }
    <p class="note"><a routerLink="/genui">Open Generative UI</a> to render the same allow-listed comparison on the Gen UI screen.</p>
  `,
})
export class BenchmarkPage {
  private readonly api = inject(ApiService);
  protected readonly providers = signal<ProviderView[]>([]);
  protected readonly selected = signal<string[]>([]);
  protected readonly dryRun = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly routing = signal<RoutingView | null>(null);
  protected readonly rows = signal<BenchmarkResultRow[]>([]);
  protected readonly trend = signal<TrendPoint[]>([]);
  protected readonly comparison = computed(() => (this.rows().length > 0 ? benchmarkComparisonSpec(this.rows()) : null));
  protected readonly trendSpec = computed(() => (this.trend().length > 0 ? qualityTrendSpec(this.trend()) : null));

  constructor() {
    this.api.providers().subscribe({
      next: (providers) => {
        this.providers.set(providers);
        const selectable = providers.filter((provider) => provider.selectable).map((provider) => provider.id);
        this.selected.set(selectable.slice(0, 2));
      },
      error: () => this.providers.set([]),
    });
    this.api.routing().subscribe({
      next: (routing) => this.routing.set(routing),
      error: () => this.routing.set(null),
    });
    this.refresh();
  }

  protected toggle(id: string): void {
    const current = this.selected();
    this.selected.set(current.includes(id) ? current.filter((item) => item !== id) : [...current, id]);
  }

  protected launch(): void {
    if (this.selected().length < 2) {
      this.error.set('Select at least two models.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.startBenchmark(this.selected(), this.dryRun()).subscribe({
      next: (run) => {
        this.busy.set(false);
        this.rows.set(run.results);
        this.refresh();
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  private refresh(): void {
    this.api.benchmarkBoard().subscribe({
      next: (board) => {
        if (board.latestComparison) {
          this.rows.set(mergeArchFactory(board.latestComparison, board.archFactoryTrend));
        }
        this.trend.set(board.archFactoryTrend);
        this.routing.set(board.routing);
      },
      error: () => {
        this.api.benchmarkTrend().subscribe({
          next: (points) => this.trend.set(points),
          error: () => undefined,
        });
      },
    });
  }
}

function mergeArchFactory(run: BenchmarkRunView, trend: TrendPoint[]): BenchmarkResultRow[] {
  const rows = [...run.results];
  const latest = [...trend].reverse().find((point) => point.overallScore != null);
  if (!latest) {
    return rows;
  }
  if (rows.some((row) => row.subject === 'ArchFactory')) {
    return rows;
  }
  rows.push({
    id: latest.id,
    subject: 'ArchFactory',
    providerId: latest.providerId,
    modelName: latest.modelName,
    localModel: true,
    latencyMs: latest.latencyMs,
    promptTokens: 0,
    completionTokens: 0,
    totalTokens: latest.totalTokens,
    tokensEstimated: latest.tokensEstimated,
    overallScore: latest.overallScore,
    schemaValid: latest.schemaValid,
    errorCount: 0,
    finished: true,
  });
  return rows;
}

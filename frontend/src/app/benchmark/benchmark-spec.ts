import { UiSpec } from '../api.service';
import { BenchmarkResultRow, TrendPoint } from '../api.service';

const ALLOWED = new Set(['kpiCard', 'table', 'barChart', 'pieChart', 'filter', 'form', 'textBlock']);

export function benchmarkComparisonSpec(rows: BenchmarkResultRow[]): UiSpec {
  const safe = rows.filter((row) => row.subject && !/https?:/i.test(row.subject + row.modelName));
  const labels = safe.map((row) => clip(row.subject));
  const passed = safe.filter((row) => row.schemaValid && row.errorCount === 0 && row.finished).length;
  const failed = Math.max(0, safe.length - passed);
  return {
    title: 'Benchmark comparison',
    description: 'Side-by-side latency, tokens, ADR score, and schema pass rate. Nothing here is approved or merged.',
    layout: 'stack',
    components: [
      {
        id: 'kpis',
        type: 'kpiCard',
        title: 'Run summary',
        props: {
          label: 'Models',
          value: String(safe.length),
          hint: 'comparison rows',
        },
      },
      {
        id: 'table',
        type: 'table',
        title: 'Model comparison',
        props: {
          columns: ['Subject', 'Model', 'Latency ms', 'Tokens', 'ADR score', 'Schema', 'Estimated'],
          rows: safe.map((row) => [
            clip(row.subject),
            clip(row.modelName),
            String(row.latencyMs),
            String(row.totalTokens),
            row.overallScore == null ? 'n/a' : row.overallScore.toFixed(2),
            row.schemaValid ? 'pass' : 'fail',
            row.tokensEstimated ? 'estimated' : 'measured',
          ]),
        },
      },
      {
        id: 'latency',
        type: 'barChart',
        title: 'Latency ms',
        props: { labels, values: safe.map((row) => row.latencyMs) },
      },
      {
        id: 'scores',
        type: 'barChart',
        title: 'ADR score',
        props: { labels, values: safe.map((row) => row.overallScore ?? 0) },
      },
      {
        id: 'pass',
        type: 'pieChart',
        title: 'Schema pass rate',
        props: { labels: ['Pass', 'Fail'], values: [passed, failed] },
      },
    ],
  };
}

export function qualityTrendSpec(points: TrendPoint[]): UiSpec {
  const scored = points.filter((point) => point.overallScore != null);
  return {
    title: 'ArchFactory quality over time',
    description: 'ArchFactory ADR scores recorded each time the factory processes an ADR.',
    layout: 'stack',
    components: [
      {
        id: 'trend-kpi',
        type: 'kpiCard',
        title: 'Latest ArchFactory score',
        props: {
          label: 'Latest score',
          value: scored.length === 0 ? 'n/a' : (scored[scored.length - 1].overallScore ?? 0).toFixed(2),
          hint: 'out of 5',
        },
      },
      {
        id: 'trend',
        type: 'barChart',
        title: 'ADR score over time',
        props: {
          labels: scored.map((point, index) => 'R' + (index + 1)),
          values: scored.map((point) => point.overallScore ?? 0),
        },
      },
      {
        id: 'note',
        type: 'textBlock',
        title: 'How to read this',
        props: {
          text: 'Each bar is one scored ArchFactory run. The human approval gate is unchanged. A higher bar is not an approval.',
        },
      },
    ],
  };
}

export function assertAllowListed(spec: UiSpec): boolean {
  return spec.components.every((component) => ALLOWED.has(component.type));
}

function clip(value: string): string {
  const text = value.replace(/https?:\/\/\S+/gi, '').trim();
  return text.length <= 40 ? text : text.slice(0, 40);
}

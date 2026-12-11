import { describe, expect, it } from 'vitest';
import { BenchmarkResultRow, TrendPoint } from '../api.service';
import { assertAllowListed, benchmarkComparisonSpec, qualityTrendSpec } from './benchmark-spec';

const rows: BenchmarkResultRow[] = [
  {
    id: '1',
    subject: 'ollama-a',
    providerId: 'ollama-a',
    modelName: 'llama',
    localModel: true,
    latencyMs: 40,
    promptTokens: 10,
    completionTokens: 12,
    totalTokens: 22,
    tokensEstimated: true,
    overallScore: 3.2,
    schemaValid: true,
    errorCount: 0,
    finished: true,
  },
  {
    id: '2',
    subject: 'ArchFactory',
    providerId: 'ollama-default',
    modelName: 'llama3.1:8b',
    localModel: true,
    latencyMs: 80,
    promptTokens: 30,
    completionTokens: 40,
    totalTokens: 70,
    tokensEstimated: false,
    overallScore: 4.1,
    schemaValid: false,
    errorCount: 1,
    finished: true,
  },
];

describe('benchmark specs', () => {
  it('builds an allow-listed comparison', () => {
    const spec = benchmarkComparisonSpec(rows);
    expect(assertAllowListed(spec)).toBe(true);
    expect(spec.components.map((component) => component.type)).toEqual([
      'kpiCard',
      'table',
      'barChart',
      'barChart',
      'pieChart',
    ]);
    const table = spec.components[1].props?.['rows'] as string[][];
    expect(table[1][0]).toBe('ArchFactory');
    expect(table[0][6]).toBe('estimated');
  });

  it('builds a quality trend from ArchFactory scores', () => {
    const points: TrendPoint[] = [
      {
        id: 'a',
        providerId: 'ollama-default',
        modelName: 'llama3.1:8b',
        overallScore: 2.4,
        schemaValid: true,
        latencyMs: 10,
        totalTokens: 4,
        tokensEstimated: true,
        createdAt: '2026-01-01T00:00:00Z',
      },
      {
        id: 'b',
        providerId: 'ollama-default',
        modelName: 'llama3.1:8b',
        overallScore: 3.8,
        schemaValid: true,
        latencyMs: 11,
        totalTokens: 5,
        tokensEstimated: false,
        createdAt: '2026-02-01T00:00:00Z',
      },
    ];
    const spec = qualityTrendSpec(points);
    expect(assertAllowListed(spec)).toBe(true);
    expect(spec.components[0].props?.['value']).toBe('3.80');
    const values = spec.components[1].props?.['values'] as number[];
    expect(values).toEqual([2.4, 3.8]);
  });
});

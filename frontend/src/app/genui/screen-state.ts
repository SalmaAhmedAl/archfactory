import { signal } from '@angular/core';
import { UiComponentModel } from '../api.service';

export class ScreenState {
  readonly status = signal('All');
}

export const SAMPLE_KPIS = [
  { label: 'Open reviews', value: '12', hint: '+3 this week' },
  { label: 'Average score', value: '3.4', hint: 'out of 5' },
  { label: 'Pending decisions', value: '5', hint: 'awaiting a human' },
];

export const SAMPLE_TABLE = {
  columns: ['ADR', 'Team', 'Score', 'Status'],
  rows: [
    ['ADR-0001 Payment cache', 'Payments', '2.8', 'Pending'],
    ['ADR-0002 Ledger outbox', 'Ledger', '4.1', 'Approved'],
    ['ADR-0003 KYC refresh', 'Compliance', '3.6', 'Pending'],
    ['ADR-0004 Card vault', 'Cards', '3.2', 'Rejected'],
  ],
};

export const SAMPLE_BARS = {
  labels: ['Payments', 'Ledger', 'Compliance', 'Cards'],
  values: [2.8, 4.1, 3.6, 3.2],
};

export const SAMPLE_PIE = {
  labels: ['Pending', 'Approved', 'Rejected'],
  values: [5, 9, 2],
};

export const SAMPLE_FILTER = ['All', 'Pending', 'Approved', 'Rejected'];

export const SAMPLE_NARRATIVE =
  'Sample figures for the Harbor Pay architecture board. They are synthetic and stay in the browser.';

export function propString(props: Record<string, unknown> | undefined, key: string): string | undefined {
  const value = props?.[key];
  return typeof value === 'string' && value.trim().length > 0 ? value : undefined;
}

export function stringList(value: unknown): string[] | undefined {
  if (!Array.isArray(value) || value.length === 0) {
    return undefined;
  }
  return value.map((item) => String(item));
}

export function numberList(value: unknown): number[] | undefined {
  if (!Array.isArray(value) || value.length === 0) {
    return undefined;
  }
  const numbers = value.map((item) => Number(item)).filter((item) => Number.isFinite(item));
  return numbers.length === value.length ? numbers : undefined;
}

export function tableFrom(model: UiComponentModel): { columns: string[]; rows: string[][] } {
  const columns = stringList(model.props?.['columns']);
  const rawRows = model.props?.['rows'];
  if (columns && Array.isArray(rawRows)) {
    const rows = rawRows
      .filter((row) => Array.isArray(row))
      .map((row) => (row as unknown[]).map((cell) => String(cell)));
    if (rows.length > 0) {
      return { columns, rows };
    }
  }
  return SAMPLE_TABLE;
}

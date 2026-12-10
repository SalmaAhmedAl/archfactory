import { Component, Type, computed, input, signal } from '@angular/core';
import {
  SAMPLE_BARS,
  SAMPLE_FILTER,
  SAMPLE_KPIS,
  SAMPLE_NARRATIVE,
  SAMPLE_PIE,
  ScreenState,
  numberList,
  propString,
  stringList,
  tableFrom,
} from './screen-state';
import { UiComponentModel } from '../api.service';

const COLORS = ['#1f4d45', '#b85c38', '#8a6232', '#3d5a80', '#2c6e49'];

@Component({
  selector: 'app-kpi-card',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <div class="kpi-row">
        @for (card of cards(); track card.label) {
          <div class="kpi">
            <span>{{ card.label }}</span>
            <strong>{{ card.value }}</strong>
            @if (card.hint) {
              <small>{{ card.hint }}</small>
            }
          </div>
        }
      </div>
    </article>
  `,
})
export class KpiCardWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly cards = computed(() => {
    const value = propString(this.model().props, 'value');
    if (value) {
      return [{
        label: propString(this.model().props, 'label') ?? this.model().title,
        value,
        hint: propString(this.model().props, 'hint'),
      }];
    }
    return SAMPLE_KPIS;
  });
}

@Component({
  selector: 'app-data-table',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <table>
        <thead>
          <tr>
            @for (column of table().columns; track column) {
              <th>{{ column }}</th>
            }
          </tr>
        </thead>
        <tbody>
          @for (row of visible(); track $index) {
            <tr>
              @for (cell of row; track $index) {
                <td>{{ cell }}</td>
              }
            </tr>
          } @empty {
            <tr><td [attr.colspan]="table().columns.length">No rows for this filter.</td></tr>
          }
        </tbody>
      </table>
    </article>
  `,
})
export class TableWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly table = computed(() => tableFrom(this.model()));
  protected readonly visible = computed(() => {
    const selected = this.state().status().toLowerCase();
    if (selected === '' || selected === 'all') {
      return this.table().rows;
    }
    return this.table().rows.filter((row) => row.some((cell) => cell.toLowerCase().includes(selected)));
  });
}

@Component({
  selector: 'app-bar-chart',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <svg viewBox="0 0 360 180" role="img" [attr.aria-label]="model().title">
        @for (bar of bars(); track bar.label) {
          <rect [attr.x]="bar.x" [attr.y]="bar.y" width="36" [attr.height]="bar.height" [attr.fill]="bar.color" rx="3" />
          <text [attr.x]="bar.x + 18" y="172" text-anchor="middle">{{ bar.label }}</text>
        }
      </svg>
    </article>
  `,
})
export class BarChartWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly bars = computed(() => {
    const labels = stringList(this.model().props?.['labels']) ?? SAMPLE_BARS.labels;
    const values = numberList(this.model().props?.['values']) ?? SAMPLE_BARS.values;
    const series = labels.map((label, index) => ({ label: label.slice(0, 10), value: values[index] ?? 0 }));
    const max = Math.max(...series.map((item) => item.value), 1);
    return series.map((item, index) => {
      const height = Math.max(4, (item.value / max) * 120);
      return {
        label: item.label,
        x: 24 + index * 56,
        y: 140 - height,
        height,
        color: COLORS[index % COLORS.length],
      };
    });
  });
}

@Component({
  selector: 'app-pie-chart',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <div class="pie-wrap">
        <svg viewBox="0 0 160 160" role="img" [attr.aria-label]="model().title">
          @for (slice of slices(); track slice.label) {
            @if (slice.circle) {
              <circle cx="80" cy="80" r="64" [attr.fill]="slice.color" />
            } @else {
              <path [attr.d]="slice.d" [attr.fill]="slice.color" />
            }
          }
        </svg>
        <ul>
          @for (slice of slices(); track slice.label) {
            <li><i [style.background]="slice.color"></i>{{ slice.label }} · {{ slice.value }}</li>
          }
        </ul>
      </div>
    </article>
  `,
})
export class PieChartWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly slices = computed(() => {
    const labels = stringList(this.model().props?.['labels']) ?? SAMPLE_PIE.labels;
    const values = numberList(this.model().props?.['values']) ?? SAMPLE_PIE.values;
    const series = labels.map((label, index) => ({ label, value: values[index] ?? 0 }));
    const total = series.reduce((sum, item) => sum + item.value, 0) || 1;
    let angle = -Math.PI / 2;
    return series.map((item, index) => {
      const sweep = (item.value / total) * Math.PI * 2;
      const start = angle;
      const end = angle + sweep;
      angle = end;
      const large = sweep > Math.PI ? 1 : 0;
      const circle = sweep >= Math.PI * 2 - 0.001;
      const x1 = 80 + 64 * Math.cos(start);
      const y1 = 80 + 64 * Math.sin(start);
      const x2 = 80 + 64 * Math.cos(end);
      const y2 = 80 + 64 * Math.sin(end);
      return {
        label: item.label,
        value: item.value,
        color: COLORS[index % COLORS.length],
        circle,
        d: `M 80 80 L ${x1} ${y1} A 64 64 0 ${large} 1 ${x2} ${y2} Z`,
      };
    });
  });
}

@Component({
  selector: 'app-filter-widget',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <label>
        {{ label() }}
        <select [value]="state().status()" (change)="choose($event)">
          @for (option of options(); track option) {
            <option [value]="option">{{ option }}</option>
          }
        </select>
      </label>
    </article>
  `,
})
export class FilterWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly label = computed(() => propString(this.model().props, 'label') ?? 'Status');
  protected readonly options = computed(() => stringList(this.model().props?.['options']) ?? SAMPLE_FILTER);

  protected choose(event: Event): void {
    this.state().status.set((event.target as HTMLSelectElement).value);
  }
}

@Component({
  selector: 'app-form-widget',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <form (submit)="preview($event)">
        @for (field of fields(); track field.name) {
          <label>
            {{ field.label }}
            <input [type]="field.inputType" [name]="field.name" />
          </label>
        }
        <button type="submit">Preview</button>
      </form>
      @if (message()) {
        <p class="note">{{ message() }}</p>
      }
    </article>
  `,
})
export class FormWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  private readonly localMessage = signal('');
  protected readonly message = computed(() => this.localMessage());
  protected readonly fields = computed(() => {
    const raw = this.model().props?.['fields'];
    if (Array.isArray(raw)) {
      const parsed = raw
        .filter((field) => field && typeof field === 'object')
        .map((field) => {
          const record = field as Record<string, unknown>;
          const name = typeof record['name'] === 'string' ? record['name'] : 'field';
          const label = typeof record['label'] === 'string' ? record['label'] : name;
          const inputType = typeof record['inputType'] === 'string' ? record['inputType'] : 'text';
          const safeType = ['text', 'number', 'date', 'select'].includes(inputType) ? inputType : 'text';
          return { name, label, inputType: safeType === 'select' ? 'text' : safeType };
        });
      if (parsed.length > 0) {
        return parsed;
      }
    }
    return [
      { name: 'team', label: 'Team', inputType: 'text' },
      { name: 'note', label: 'Decision note', inputType: 'text' },
    ];
  });

  protected preview(event: Event): void {
    event.preventDefault();
    this.localMessage.set('Preview only. This form does not submit and does not approve anything.');
  }
}

@Component({
  selector: 'app-text-block',
  template: `
    <article class="widget">
      <h3>{{ model().title }}</h3>
      <p class="prose">{{ text() }}</p>
    </article>
  `,
})
export class TextBlockWidget {
  readonly model = input.required<UiComponentModel>();
  readonly state = input.required<ScreenState>();
  protected readonly text = computed(() =>
    propString(this.model().props, 'text') ?? propString(this.model().props, 'body') ?? SAMPLE_NARRATIVE);
}

export const WIDGETS: Record<UiComponentModel['type'], Type<unknown>> = {
  kpiCard: KpiCardWidget,
  table: TableWidget,
  barChart: BarChartWidget,
  pieChart: PieChartWidget,
  filter: FilterWidget,
  form: FormWidget,
  textBlock: TextBlockWidget,
};

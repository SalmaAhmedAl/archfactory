import { Component, effect, input, viewChild, ViewContainerRef } from '@angular/core';
import { UiSpec } from '../api.service';
import { ScreenState } from './screen-state';
import { WIDGETS } from './widgets';

@Component({
  selector: 'app-spec-renderer',
  template: `
    <section class="rendered">
      <header class="rendered-head">
        <h2>{{ spec().title }}</h2>
        @if (spec().description) {
          <p>{{ spec().description }}</p>
        }
      </header>
      <div
        class="screen"
        [class.layout-stack]="spec().layout === 'stack'"
        [class.layout-grid]="spec().layout === 'grid'"
        [class.layout-split]="spec().layout === 'split'"
      >
        <ng-container #host />
      </div>
    </section>
  `,
})
export class SpecRenderer {
  readonly spec = input.required<UiSpec>();
  private readonly host = viewChild.required('host', { read: ViewContainerRef });
  private readonly state = new ScreenState();

  constructor() {
    effect(() => {
      const spec = this.spec();
      const container = this.host();
      container.clear();
      for (const component of spec.components) {
        const type = WIDGETS[component.type];
        if (!type) {
          continue;
        }
        const ref = container.createComponent(type);
        ref.setInput('model', component);
        ref.setInput('state', this.state);
      }
    });
  }
}

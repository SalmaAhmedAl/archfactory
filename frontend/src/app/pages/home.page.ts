import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    <section class="hero">
      <p class="eyebrow">Architecture &amp; R&amp;D · local demo</p>
      <h1>ArchFactory</h1>
      <p class="lede">The software factory that builds and reviews architecture. A description becomes a screen, a work item becomes a draft, and an ADR is scored on this machine. A human approves every artifact.</p>
    </section>
    <section class="cards">
      <a routerLink="/genui">
        <span>Day 1</span>
        <h2>Generative UI</h2>
        <p>Describe a screen. The local model returns a JSON spec, and the page renders it from an allow-list of components.</p>
      </a>
      <a routerLink="/factory">
        <span>Day 2</span>
        <h2>Software factory</h2>
        <p>A mocked work item becomes a plan, a Java stub, an ADR draft, and a simulated draft merge request. It is never merged.</p>
      </a>
      <a routerLink="/review">
        <span>Day 3</span>
        <h2>ADR review</h2>
        <p>Score the sample ADR, or the draft the factory just wrote. Security and non-functional gaps are meant to show.</p>
      </a>
      <a routerLink="/benchmark">
        <span>Compare</span>
        <h2>Benchmark</h2>
        <p>Run the same ADR task across models. ArchFactory's own scores stay on the board, and the router can follow them.</p>
      </a>
    </section>
    <p class="quiet">Every model call is hashed into an append-only audit log. Open the <a routerLink="/audit">audit viewer</a> after you try a feature.</p>
  `,
})
export class HomePage {}

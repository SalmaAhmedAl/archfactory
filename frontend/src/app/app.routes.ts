import { Routes } from '@angular/router';
import { HomePage } from './pages/home.page';
import { ReviewPage } from './pages/review.page';
import { GenUiPage } from './pages/genui.page';
import { FactoryPage } from './pages/factory.page';
import { BenchmarkPage } from './pages/benchmark.page';
import { AuditPage } from './pages/audit.page';

export const routes: Routes = [
  { path: '', component: HomePage },
  { path: 'review', component: ReviewPage },
  { path: 'genui', component: GenUiPage },
  { path: 'factory', component: FactoryPage },
  { path: 'benchmark', component: BenchmarkPage },
  { path: 'audit', component: AuditPage },
];

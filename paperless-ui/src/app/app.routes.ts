import { Routes } from '@angular/router';
import { Categories } from './pages/categories';
import { Dashboard } from './pages/dashboard';
import { DocumentDetail } from './pages/document-detail';
import { Labels } from './pages/labels';

export const routes: Routes = [
  { path: '', component: Dashboard },
  { path: 'categories', component: Categories },
  { path: 'labels', component: Labels },
  { path: 'documents/new', component: DocumentDetail },
  { path: 'documents/:id', component: DocumentDetail },
  { path: '**', redirectTo: '' },
];

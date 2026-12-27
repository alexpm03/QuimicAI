import { Routes } from '@angular/router';

import { Practicar } from './practicar/practicar';

export const routes: Routes = [
  { path: '', component: Practicar, title: 'Practicar · Moléculas' },
  {
    path: 'progreso',
    loadComponent: () => import('./progreso/progreso').then((m) => m.Progreso),
    title: 'Progreso · Moléculas',
  },
  {
    path: 'entrar',
    loadComponent: () => import('./cuenta/entrar').then((m) => m.Entrar),
    title: 'Entrar · Moléculas',
  },
  {
    path: 'identificar',
    loadComponent: () => import('./portal/portal').then((m) => m.Portal),
    title: 'Identificar · Moléculas',
  },
  {
    path: 'laboratorio',
    loadComponent: () => import('./laboratorio/laboratorio').then((m) => m.Laboratorio),
    title: 'Laboratorio · Moléculas',
  },
  { path: '**', redirectTo: '' },
];

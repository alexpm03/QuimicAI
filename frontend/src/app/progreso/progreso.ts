import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { PracticaService, ProgresoPractica } from '../practicar/practica.service';

@Component({
  selector: 'app-progreso',
  imports: [RouterLink],
  templateUrl: './progreso.html',
  styleUrl: './progreso.scss',
})
export class Progreso {
  protected readonly progreso = signal<ProgresoPractica | null>(null);
  protected readonly sinCuenta = signal(false);
  protected readonly error = signal('');
  protected readonly dominados = computed(() => this.sumar((t) => t.dominados));
  protected readonly total = computed(() => this.sumar((t) => t.total));
  protected readonly pendientes = computed(() => this.sumar((t) => t.pendientes));
  protected readonly acierto = computed(() => {
    const p = this.progreso();
    return p?.respuestas ? `${Math.round((p.aciertos / p.respuestas) * 100)} %` : '–';
  });

  constructor() {
    inject(PracticaService)
      .progreso()
      .subscribe({
        next: (progreso) => this.progreso.set(progreso),
        error: (error: HttpErrorResponse) =>
          error.status === 401
            ? this.sinCuenta.set(true)
            : this.error.set(
                'No se ha podido cargar tu progreso. Recarga la página en un momento.',
              ),
      });
  }

  private sumar(valor: (tema: ProgresoPractica['temas'][number]) => number): number {
    return (this.progreso()?.temas ?? []).reduce((suma, tema) => suma + valor(tema), 0);
  }
}

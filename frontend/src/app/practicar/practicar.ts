import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';

import { CuentaService } from '../cuenta/cuenta.service';
import { EditorMoleculas, EditorService } from './editor.service';
import { Correccion, PracticaService, Pregunta } from './practica.service';

const NIVELES = ['', 'Básico', 'Medio', 'Difícil'];

@Component({
  selector: 'app-practicar',
  imports: [RouterLink],
  templateUrl: './practicar.html',
  styleUrl: './practicar.scss',
})
export class Practicar implements OnInit {
  private readonly practica = inject(PracticaService);
  private readonly editores = inject(EditorService);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly cuenta = inject(CuentaService);

  private editor: EditorMoleculas | null = null;
  protected readonly editorListo = signal(false);
  protected readonly temas = signal<string[]>([]);
  protected readonly tema = signal('');
  protected readonly pregunta = signal<Pregunta | null>(null);
  protected readonly correccion = signal<Correccion | null>(null);
  protected readonly solucion = signal<SafeUrl | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly nivel = computed(() => NIVELES[this.pregunta()?.nivel ?? 0]);
  /** Ya se ha resuelto o se ha visto la solución: solo queda pasar a la siguiente. */
  protected readonly terminada = computed(() => !!this.correccion()?.correcta || !!this.solucion());

  ngOnInit(): void {
    this.practica
      .temas()
      .subscribe({ next: (temas) => this.temas.set(temas), error: () => this.temas.set([]) });
    this.siguiente();
    this.editores
      .crear('editor-molecula')
      .then((editor) => {
        this.editor = editor;
        this.editorListo.set(true);
      })
      .catch(() =>
        this.error.set('No se ha podido cargar el editor de moléculas. Recarga la página.'),
      );
  }

  protected elegirTema(evento: Event): void {
    this.tema.set((evento.target as HTMLSelectElement).value);
    this.siguiente();
  }

  protected siguiente(): void {
    this.ocupado.set(true);
    this.practica.siguiente(this.tema(), this.pregunta()?.clave ?? null).subscribe({
      next: (pregunta) => {
        this.pregunta.set(pregunta);
        this.correccion.set(null);
        this.solucion.set(null);
        this.editor?.reset();
        this.terminar();
      },
      error: () => this.fallar(),
    });
  }

  protected comprobar(): void {
    const pregunta = this.pregunta();
    if (!pregunta || !this.editor) {
      return;
    }
    this.ocupado.set(true);
    this.practica.responder(pregunta.clave, this.editor.smiles()).subscribe({
      next: (correccion) => {
        this.correccion.set(correccion);
        this.terminar();
      },
      error: () => this.fallar(),
    });
  }

  protected verSolucion(): void {
    const pregunta = this.pregunta();
    if (!pregunta) {
      return;
    }
    this.ocupado.set(true);
    this.practica.solucion(pregunta.clave).subscribe({
      next: ({ svg }) => {
        // Como imagen y no como HTML: un SVG dentro de <img> no puede ejecutar nada
        const url = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
        this.solucion.set(this.sanitizer.bypassSecurityTrustUrl(url));
        this.correccion.set(null);
        this.terminar();
      },
      error: () => this.fallar(),
    });
  }

  private terminar(): void {
    this.ocupado.set(false);
    this.error.set('');
  }

  private fallar(): void {
    this.ocupado.set(false);
    this.error.set('No hay conexión con el servidor. Espera un momento y vuelve a intentarlo.');
  }
}

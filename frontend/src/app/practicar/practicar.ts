import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { CuentaService } from '../cuenta/cuenta.service';
import { EditorMoleculas, EditorService } from './editor.service';
import { Foto, FotoService, LecturaFoto } from './foto.service';
import { Correccion, PracticaService, Pregunta } from './practica.service';

const SIN_CONEXION = 'No hay conexión con el servidor. Espera un momento y vuelve a intentarlo.';
const NIVELES = ['', 'Básico', 'Medio', 'Difícil'];

@Component({
  selector: 'app-practicar',
  imports: [RouterLink],
  templateUrl: './practicar.html',
  styleUrl: './practicar.scss',
})
export class Practicar implements OnInit, OnDestroy {
  private readonly practica = inject(PracticaService);
  private readonly editores = inject(EditorService);
  private readonly fotos = inject(FotoService);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly cuenta = inject(CuentaService);

  private editor: EditorMoleculas | null = null;
  protected readonly editorListo = signal(false);
  protected readonly temas = signal<string[]>([]);
  protected readonly tema = signal('');
  protected readonly pregunta = signal<Pregunta | null>(null);
  protected readonly correccion = signal<Correccion | null>(null);
  protected readonly solucion = signal<SafeUrl | null>(null);
  /** La foto que se ha subido, con lo que se ha leído en ella (null mientras se lee). */
  protected readonly foto = signal<(Foto & { url: string }) | null>(null);
  protected readonly lectura = signal<LecturaFoto | null>(null);
  protected readonly leyendo = signal(false);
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

  ngOnDestroy(): void {
    this.quitarFoto();
  }

  protected async elegirFoto(evento: Event): Promise<void> {
    const campo = evento.target as HTMLInputElement;
    const archivo = campo.files?.[0];
    // Así se puede volver a elegir la misma foto
    campo.value = '';
    if (!archivo || !this.editor) {
      return;
    }
    this.quitarFoto();
    this.correccion.set(null);
    this.error.set('');
    this.ocupado.set(true);
    this.leyendo.set(true);
    try {
      const foto = await this.fotos.preparar(archivo).catch(() => {
        throw new Error('No se ha podido abrir la foto. Prueba con un JPG o un PNG.');
      });
      this.foto.set({ ...foto, url: URL.createObjectURL(foto.datos) });
      const lectura = await firstValueFrom(this.fotos.leer(foto));
      this.lectura.set(lectura);
      this.editor.readMolFile(lectura.mol);
    } catch (e) {
      this.quitarFoto();
      this.error.set(this.explicar(e));
    } finally {
      this.leyendo.set(false);
      this.ocupado.set(false);
    }
  }

  /** El tamaño de los puntos que marcan los átomos, para que se vean igual en cualquier foto. */
  protected radio(foto: Foto): number {
    return Math.max(foto.ancho, foto.alto) / 90;
  }

  protected quitarFoto(): void {
    const foto = this.foto();
    if (foto) {
      URL.revokeObjectURL(foto.url);
    }
    this.foto.set(null);
    this.lectura.set(null);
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
        this.quitarFoto();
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

  private explicar(e: unknown): string {
    if (e instanceof HttpErrorResponse) {
      return e.status === 400 && e.error?.error ? e.error.error : SIN_CONEXION;
    }
    return e instanceof Error ? e.message : SIN_CONEXION;
  }

  private fallar(): void {
    this.ocupado.set(false);
    this.error.set(SIN_CONEXION);
  }
}

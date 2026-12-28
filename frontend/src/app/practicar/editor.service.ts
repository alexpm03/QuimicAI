import { Injectable } from '@angular/core';

/** Lo que usamos de JSME (https://jsme-editor.github.io, licencia BSD), el editor de moléculas. */
export interface EditorMoleculas {
  smiles(): string;
  reset(): void;
  readMolFile(mol: string): void;
  setSize(ancho: string, alto: string): void;
}

interface VentanaConJsme extends Window {
  jsmeOnLoad?: () => void;
  JSApplet?: {
    JSME: new (id: string, ancho: string, alto: string, opciones: object) => EditorMoleculas;
  };
}

/** Carga JSME la primera vez que hace falta: son unos 400 KB que las demás páginas no necesitan. */
@Injectable({ providedIn: 'root' })
export class EditorService {
  private carga: Promise<void> | null = null;

  async crear(idElemento: string): Promise<EditorMoleculas> {
    await this.cargar();
    const { JSApplet } = window as VentanaConJsme;
    return new JSApplet!.JSME(idElemento, '100%', '380px', {
      // Sin consultas ni reacciones; con botones de O, N y halógenos a la izquierda
      options: 'noquery,noreaction,nostereo,nopaste,nocanonize,nosearchinchiKey',
    });
  }

  private cargar(): Promise<void> {
    this.carga ??= new Promise<void>((listo, fallo) => {
      const ventana = window as VentanaConJsme;
      ventana.jsmeOnLoad = () => listo();
      const script = document.createElement('script');
      script.src = 'jsme/jsme.nocache.js';
      script.onerror = () => {
        this.carga = null;
        fallo(new Error('No se ha podido cargar el editor.'));
      };
      document.head.append(script);
    });
    return this.carga;
  }
}

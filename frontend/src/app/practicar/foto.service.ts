import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Lo que devuelve POST /api/lectura (LecturaController.Respuesta en Java). */
export interface LecturaFoto {
  /** La molécula leída, para abrirla en el editor. */
  mol: string;
  /** false: conviene repasarla con más cuidado. */
  segura: boolean;
  /** x e y van de 0 a 1 respecto a la foto. */
  atomos: { simbolo: string; x: number; y: number }[];
  enlaces: { a: number; b: number; orden: number }[];
}

export interface Foto {
  datos: Blob;
  ancho: number;
  alto: number;
}

/** El servidor trabaja a este tamaño: mandar más solo gastaría datos del móvil. */
const LADO_MAXIMO = 1500;

@Injectable({ providedIn: 'root' })
export class FotoService {
  private readonly http = inject(HttpClient);

  /** Endereza la foto (los móviles las guardan giradas), la reduce y la pasa a JPEG. */
  async preparar(archivo: Blob): Promise<Foto> {
    const imagen = await createImageBitmap(archivo, { imageOrientation: 'from-image' });
    const escala = Math.min(1, LADO_MAXIMO / Math.max(imagen.width, imagen.height));
    const lienzo = document.createElement('canvas');
    lienzo.width = Math.max(1, Math.round(imagen.width * escala));
    lienzo.height = Math.max(1, Math.round(imagen.height * escala));
    const pincel = lienzo.getContext('2d')!;
    pincel.fillStyle = '#fff';
    pincel.fillRect(0, 0, lienzo.width, lienzo.height);
    pincel.imageSmoothingQuality = 'high';
    pincel.drawImage(imagen, 0, 0, lienzo.width, lienzo.height);
    imagen.close();
    const datos = await new Promise<Blob | null>((listo) =>
      lienzo.toBlob(listo, 'image/jpeg', 0.92),
    );
    if (!datos) {
      throw new Error('No se ha podido preparar la foto.');
    }
    return { datos, ancho: lienzo.width, alto: lienzo.height };
  }

  leer(foto: Foto): Observable<LecturaFoto> {
    const formulario = new FormData();
    formulario.append('foto', foto.datos, 'foto.jpg');
    return this.http.post<LecturaFoto>('/api/lectura', formulario);
  }
}

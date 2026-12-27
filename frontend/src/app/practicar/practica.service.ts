import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface Pregunta {
  clave: string;
  tema: string;
  nivel: number;
  nombre: string;
}

export interface Correccion {
  correcta: boolean;
  fallo: 'NO_VALIDA' | 'ATOMOS' | 'ENLACES' | 'GRUPO_FUNCIONAL' | 'POSICION' | null;
  mensaje: string;
}

export interface TemaProgreso {
  tema: string;
  total: number;
  practicados: number;
  dominados: number;
  /** Los que toca repasar ahora. */
  pendientes: number;
}

export interface ProgresoPractica {
  respuestas: number;
  aciertos: number;
  temas: TemaProgreso[];
}

@Injectable({ providedIn: 'root' })
export class PracticaService {
  private readonly http = inject(HttpClient);

  temas(): Observable<string[]> {
    return this.http.get<string[]>('/api/practica/temas');
  }

  /** tema vacío = todos; anterior evita que salga dos veces seguidas el mismo. */
  siguiente(tema: string, anterior: string | null): Observable<Pregunta> {
    const params: Record<string, string> = {};
    if (tema) {
      params['tema'] = tema;
    }
    if (anterior) {
      params['anterior'] = anterior;
    }
    return this.http.get<Pregunta>('/api/practica/siguiente', { params });
  }

  responder(clave: string, smiles: string): Observable<Correccion> {
    return this.http.post<Correccion>(`/api/practica/${clave}/respuesta`, { smiles });
  }

  solucion(clave: string): Observable<{ svg: string }> {
    return this.http.post<{ svg: string }>(`/api/practica/${clave}/solucion`, null);
  }

  progreso(): Observable<ProgresoPractica> {
    return this.http.get<ProgresoPractica>('/api/practica/progreso');
  }
}

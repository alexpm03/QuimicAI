import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

interface Sesion {
  nombre: string | null;
}

/**
 * La sesión vive en una cookie HttpOnly que JavaScript no puede leer: aquí solo se guarda el nombre.
 * Cada petición que escribe lleva además el token CSRF, que Angular copia solo de la cookie XSRF-TOKEN.
 */
@Injectable({ providedIn: 'root' })
export class CuentaService {
  private readonly http = inject(HttpClient);
  private readonly _nombre = signal<string | null>(null);

  /** null si no se ha entrado con ninguna cuenta. */
  readonly nombre = this._nombre.asReadonly();

  comprobar(): void {
    this.sesion().subscribe({ error: () => this._nombre.set(null) });
  }

  entrar(email: string, clave: string): Observable<Sesion> {
    const formulario = new HttpParams({ fromObject: { email, clave } });
    return this.http
      .post<void>('/api/cuenta/entrar', formulario)
      .pipe(switchMap(() => this.sesion()));
  }

  registrar(nombre: string, email: string, clave: string): Observable<Sesion> {
    return this.http
      .post<Sesion>('/api/cuenta/registro', { nombre, email, clave })
      .pipe(switchMap(() => this.entrar(email, clave)));
  }

  salir(): Observable<Sesion> {
    return this.http.post<void>('/api/cuenta/salir', null).pipe(switchMap(() => this.sesion()));
  }

  /** También renueva la cookie CSRF, que cambia al entrar y al salir. */
  private sesion(): Observable<Sesion> {
    return this.http
      .get<Sesion>('/api/cuenta')
      .pipe(tap((sesion) => this._nombre.set(sesion.nombre)));
  }
}

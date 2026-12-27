import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';

import { CuentaService } from './cuenta.service';

@Component({
  selector: 'app-entrar',
  imports: [ReactiveFormsModule],
  templateUrl: './entrar.html',
  styleUrl: './entrar.scss',
})
export class Entrar {
  private readonly cuenta = inject(CuentaService);
  private readonly router = inject(Router);

  protected readonly nueva = signal(false);
  protected readonly enviando = signal(false);
  protected readonly error = signal('');
  protected readonly formulario = inject(FormBuilder).nonNullable.group({
    nombre: ['', [Validators.maxLength(60)]],
    email: ['', [Validators.required, Validators.email]],
    clave: ['', [Validators.required, Validators.maxLength(72)]],
  });

  protected cambiarModo(): void {
    this.nueva.update((nueva) => !nueva);
    this.error.set('');
  }

  protected enviar(): void {
    const { nombre, email, clave } = this.formulario.getRawValue();
    const problema = this.revisar(nombre, clave);
    if (problema) {
      this.error.set(problema);
      return;
    }
    this.error.set('');
    this.enviando.set(true);
    const peticion = this.nueva()
      ? this.cuenta.registrar(nombre, email, clave)
      : this.cuenta.entrar(email, clave);
    peticion.subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: (error: HttpErrorResponse) => {
        this.enviando.set(false);
        this.error.set(this.explicarError(error));
      },
    });
  }

  private revisar(nombre: string, clave: string): string {
    if (this.nueva() && !nombre.trim()) {
      return 'Escribe tu nombre.';
    }
    if (this.formulario.controls.email.invalid) {
      return 'Escribe un email válido.';
    }
    if (this.nueva() && clave.length < 8) {
      return 'La contraseña debe tener al menos 8 caracteres.';
    }
    return clave ? '' : 'Escribe tu contraseña.';
  }

  private explicarError(error: HttpErrorResponse): string {
    if (error.status === 401) {
      return 'El email o la contraseña no son correctos.';
    }
    return (
      error.error?.error ??
      'No se ha podido conectar con el servidor. Inténtalo de nuevo en un momento.'
    );
  }
}

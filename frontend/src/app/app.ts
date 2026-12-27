import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { CuentaService } from './cuenta/cuenta.service';

/** Marco común de todas las páginas: cabecera con la navegación y, debajo, la página activa. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly cuenta = inject(CuentaService);
  private readonly router = inject(Router);

  constructor() {
    this.cuenta.comprobar();
  }

  protected salir(): void {
    this.cuenta.salir().subscribe(() => this.router.navigateByUrl('/entrar'));
  }
}

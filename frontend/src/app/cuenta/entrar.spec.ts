import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { CuentaService } from './cuenta.service';
import { Entrar } from './entrar';

describe('Entrar', () => {
  let fixture: ComponentFixture<Entrar>;
  let http: HttpTestingController;
  let pagina: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Entrar],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: '', children: [] }]),
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(Entrar);
    http = TestBed.inject(HttpTestingController);
    pagina = fixture.nativeElement;
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function escribir(campo: string, valor: string): void {
    const entrada = pagina.querySelector<HTMLInputElement>(`[formcontrolname=${campo}]`)!;
    entrada.value = valor;
    entrada.dispatchEvent(new Event('input'));
  }

  async function enviar(): Promise<void> {
    pagina.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('entra y recuerda el nombre', async () => {
    escribir('email', 'ana@ejemplo.test');
    escribir('clave', 'carbono-14');
    await enviar();
    http.expectOne('/api/cuenta/entrar').flush(null);
    http.expectOne('/api/cuenta').flush({ nombre: 'Ana' });

    expect(TestBed.inject(CuentaService).nombre()).toBe('Ana');
  });

  it('no dice si lo que falla es el email o la contraseña', async () => {
    escribir('email', 'ana@ejemplo.test');
    escribir('clave', 'mal');
    await enviar();
    http.expectOne('/api/cuenta/entrar').flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();

    expect(pagina.querySelector('[role=alert]')?.textContent).toBe(
      'El email o la contraseña no son correctos.',
    );
  });

  it('al crear una cuenta pide una contraseña de 8 caracteres antes de llamar al servidor', async () => {
    pagina.querySelector<HTMLButtonElement>('.enlace')!.click();
    await fixture.whenStable();
    escribir('nombre', 'Ana');
    escribir('email', 'ana@ejemplo.test');
    escribir('clave', 'corta');
    await enviar();

    expect(pagina.querySelector('[role=alert]')?.textContent).toContain('al menos 8 caracteres');
  });
});

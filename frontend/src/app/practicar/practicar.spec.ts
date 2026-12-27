import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { EditorService } from './editor.service';
import { Practicar } from './practicar';

describe('Practicar', () => {
  // JSME necesita un navegador de verdad: aquí se cambia por un editor con un dibujo fijo
  const editor = { smiles: () => 'COC', reset: vi.fn(), setSize: () => undefined };
  let fixture: ComponentFixture<Practicar>;
  let http: HttpTestingController;
  let pagina: HTMLElement;

  const pedirSiguiente = () => http.expectOne((p) => p.url === '/api/practica/siguiente');
  const boton = (texto: string) =>
    [...pagina.querySelectorAll('button')].find(
      (b) => b.textContent?.trim() === texto,
    ) as HTMLButtonElement;

  beforeEach(async () => {
    editor.reset.mockClear();
    await TestBed.configureTestingModule({
      imports: [Practicar],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: EditorService, useValue: { crear: () => Promise.resolve(editor) } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Practicar);
    pagina = fixture.nativeElement;
    fixture.detectChanges();
    http.expectOne('/api/practica/temas').flush(['Alcanos', 'Éteres']);
    pedirSiguiente().flush({ clave: 'etanol', tema: 'Alcoholes', nivel: 1, nombre: 'etanol' });
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function comprobar(correcta: boolean, mensaje: string): Promise<void> {
    boton('Comprobar').click();
    const peticion = http.expectOne('/api/practica/etanol/respuesta');
    expect(peticion.request.body).toEqual({ smiles: 'COC' });
    peticion.flush({ correcta, fallo: correcta ? null : 'GRUPO_FUNCIONAL', mensaje });
    await fixture.whenStable();
  }

  it('explica el fallo y deja volver a intentarlo', async () => {
    await comprobar(false, 'Has dibujado un éter.');

    expect(pagina.querySelector('.resultado__texto--mal')?.textContent).toContain(
      'Has dibujado un éter.',
    );
    expect(boton('Comprobar')).toBeTruthy();
  });

  it('al acertar pasa a otra molécula con el lienzo limpio', async () => {
    await comprobar(true, '¡Correcto!');
    boton('Siguiente molécula').click();
    const peticion = pedirSiguiente();
    expect(peticion.request.params.get('anterior')).toBe('etanol');
    peticion.flush({ clave: 'propano', tema: 'Alcanos', nivel: 1, nombre: 'propano' });
    await fixture.whenStable();

    expect(pagina.querySelector('h1')?.textContent).toBe('propano');
    expect(pagina.querySelector('.resultado__texto')).toBeNull();
    expect(editor.reset).toHaveBeenCalled();
  });

  it('enseña la solución como imagen', async () => {
    boton('Ver la solución').click();
    http
      .expectOne('/api/practica/etanol/solucion')
      .flush({ svg: '<svg xmlns="http://www.w3.org/2000/svg"/>' });
    await fixture.whenStable();

    expect(pagina.querySelector('figure img')?.getAttribute('src')).toMatch(
      /^data:image\/svg\+xml/,
    );
    expect(boton('Siguiente molécula')).toBeTruthy();
  });

  it('avisa si el servidor no responde', async () => {
    boton('Comprobar').click();
    http.expectOne('/api/practica/etanol/respuesta').error(new ProgressEvent('error'));
    await fixture.whenStable();

    expect(pagina.textContent).toContain('No hay conexión con el servidor');
  });
});

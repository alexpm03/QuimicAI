import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { Prediccion } from '../prediccion.service';
import { Portal } from './portal';

const FENOL: Prediccion = {
  compuesto: 'fenol',
  nombre: 'Fenol',
  formula: 'C6H6O',
  iupac: 'fenol',
  confianza: 0.95,
  ranking: [{ compuesto: 'fenol', nombre: 'Fenol', probabilidad: 0.95 }],
  letras: { oxigenos: 1, nitrogenos: 0, redDecia: 'Tolueno', desconocida: false },
};

describe('Portal', () => {
  let fixture: ComponentFixture<Portal>;
  let http: HttpTestingController;
  let pagina: HTMLElement;

  beforeEach(async () => {
    // jsdom no sabe crear URLs de archivos ni desplazar la página
    URL.createObjectURL = () => 'blob:prueba';
    URL.revokeObjectURL = () => undefined;
    Element.prototype.scrollIntoView = () => undefined;
    await TestBed.configureTestingModule({
      imports: [Portal],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(Portal);
    http = TestBed.inject(HttpTestingController);
    pagina = fixture.nativeElement;
    http.expectOne('/api/compuestos').flush([]);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function subir(archivo: File): Promise<void> {
    const selector = pagina.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(selector, 'files', { value: [archivo], configurable: true });
    selector.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  const imagen = () => new File(['x'], 'fenol.png', { type: 'image/png' });

  it('enseña el compuesto y explica la corrección del lector', async () => {
    await subir(imagen());
    http.expectOne('/api/predict').flush(FENOL);
    await fixture.whenStable();

    expect(pagina.querySelector('.ficha__nombre')?.textContent).toBe('Fenol');
    expect(pagina.textContent).toContain('Letras leídas: 1 O.');
    expect(pagina.textContent).toContain('Por la forma parecía tolueno');
  });

  it('avisa si la molécula no está en la lista', async () => {
    await subir(imagen());
    http
      .expectOne('/api/predict')
      .flush({ ...FENOL, letras: { ...FENOL.letras!, desconocida: true } });
    await fixture.whenStable();

    expect(pagina.textContent).toContain('seguramente no está en mi lista');
  });

  it('rechaza un PDF sin llamar al servidor', async () => {
    await subir(new File(['x'], 'apuntes.pdf', { type: 'application/pdf' }));

    expect(pagina.querySelector('.linea--error')?.textContent).toContain('no es una imagen');
  });

  it('enseña el motivo que da el servidor cuando rechaza la imagen', async () => {
    await subir(imagen());
    http
      .expectOne('/api/predict')
      .flush({ error: 'La imagen está dañada.' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();

    expect(pagina.querySelector('.linea--error')?.textContent).toContain('La imagen está dañada.');
  });

  it('analiza un ejemplo al pulsarlo', async () => {
    pagina.querySelector<HTMLButtonElement>('.ejemplo')!.click();
    http.expectOne('ejemplos/cafeina.png').flush(new Blob(['x']));
    await fixture.whenStable();

    const peticion = http.expectOne('/api/predict');
    expect((peticion.request.body.get('imagen') as File).name).toBe('cafeina.png');
    peticion.flush(FENOL);
  });
});

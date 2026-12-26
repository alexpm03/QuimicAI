import { formatearPorcentaje, partesFormula } from './compuestos';

describe('partesFormula', () => {
  it('separa cada elemento de su subíndice', () => {
    expect(partesFormula('C8H10N4O2')).toEqual([
      { elemento: 'C', indice: '8' },
      { elemento: 'H', indice: '10' },
      { elemento: 'N', indice: '4' },
      { elemento: 'O', indice: '2' },
    ]);
  });

  it('entiende símbolos de dos letras y elementos sin subíndice', () => {
    expect(partesFormula('CH3Cl')).toEqual([
      { elemento: 'C', indice: '' },
      { elemento: 'H', indice: '3' },
      { elemento: 'Cl', indice: '' },
    ]);
  });
});

describe('formatearPorcentaje', () => {
  it('no redondea a 100 % una confianza que no es total', () => {
    expect(formatearPorcentaje(0.99998)).toBe('99,998 %');
  });

  it('resume los valores diminutos', () => {
    expect(formatearPorcentaje(0.00001)).toBe('< 0,01 %');
  });
});

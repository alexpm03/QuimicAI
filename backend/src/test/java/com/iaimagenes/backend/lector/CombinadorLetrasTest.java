package com.iaimagenes.backend.lector;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.iaimagenes.backend.prediccion.Prediccion;
import com.iaimagenes.backend.prediccion.Prediccion.Probabilidad;

class CombinadorLetrasTest {

    private static final Path COMPUESTOS = Path.of("../datos/compuestos_pubchem.csv");

    private CombinadorLetras combinador;

    @BeforeEach
    void crear() throws Exception {
        combinador = new CombinadorLetras(COMPUESTOS);
    }

    private static LectorLetras.Resultado leidas(int oxigenos, int nitrogenos) {
        return new LectorLetras.Resultado(List.of(), oxigenos, nitrogenos);
    }

    private static Prediccion red(Probabilidad... ranking) {
        return new Prediccion(ranking[0].compuesto(), ranking[0].probabilidad(), List.of(ranking));
    }

    @Test
    void cuentaLosAtomosAPartirDelSmiles() throws Exception {
        assertArrayEquals(new int[] {2, 4}, CombinadorLetras.letrasPorCompuesto(COMPUESTOS).get("cafeina"));
    }

    @Test
    void laLetraOCorrigeToluenoPorFenol() {
        Prediccion corregida = combinador.reordenar(
                red(new Probabilidad("tolueno", 0.8), new Probabilidad("fenol", 0.2)), leidas(1, 0));

        assertEquals("fenol", corregida.compuesto());
        // tolueno: 0,8 x 0,05 = 0,04 frente a 0,2 -> 0,2 / 0,24
        assertEquals(0.2 / 0.24, corregida.confianza(), 1e-9);
        assertEquals(1, corregida.ranking().stream().mapToDouble(Probabilidad::probabilidad).sum(), 1e-9);
    }

    @Test
    void siLasLetrasEncajanNoCambiaNada() {
        Prediccion original = red(new Probabilidad("tolueno", 0.7), new Probabilidad("benceno", 0.3));

        Prediccion corregida = combinador.reordenar(original, leidas(0, 0));

        assertEquals("tolueno", corregida.compuesto());
        assertEquals(0.7, corregida.confianza(), 1e-9);
    }

    @Test
    void avisaSiNingunCompuestoTieneEsasLetras() {
        assertTrue(combinador.algunoEncaja(leidas(2, 4)));
        assertFalse(combinador.algunoEncaja(leidas(0, 3)));
    }
}

package com.iaimagenes.backend.lectura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.iaimagenes.backend.practica.Corrector;

class BocetoTest {

    private final Corrector corrector = new Corrector();

    /** Átomos en fila; los enlaces, como "a-b-orden". */
    private static Boceto boceto(List<String> simbolos, String... enlaces) {
        List<Boceto.Atomo> atomos = new ArrayList<>();
        for (int i = 0; i < simbolos.size(); i++) {
            atomos.add(new Boceto.Atomo(simbolos.get(i), 30 * i, i % 2 * 15, 0.9));
        }
        List<Boceto.Enlace> lista = new ArrayList<>();
        for (String e : enlaces) {
            String[] n = e.split("-");
            lista.add(new Boceto.Enlace(Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]), 0.8));
        }
        return new Boceto(atomos, lista);
    }

    private void esLaMisma(Boceto b, String smiles) throws Exception {
        assertThat(b.esPosible()).isTrue();
        assertThat(corrector.canonico(b.smiles())).isEqualTo(corrector.canonico(smiles));
    }

    @Test
    void separaLosGruposEscritosDeUnaVez() throws Exception {
        esLaMisma(boceto(List.of("C", "COOH"), "0-1-1").separarGrupos(), "CC(=O)O");
        esLaMisma(boceto(List.of("C", "CHO"), "0-1-1").separarGrupos(), "CC=O");
        esLaMisma(boceto(List.of("C", "CO", "O", "C"), "0-1-1", "1-2-1", "2-3-1").separarGrupos(), "CC(=O)OC");
    }

    @Test
    void unBencenoConCirculoEsUnBenceno() throws Exception {
        Boceto anillo = boceto(List.of("C", "C", "C", "C", "C", "C", "O"),
                "0-1-4", "1-2-4", "2-3-4", "3-4-4", "4-5-4", "5-0-4", "5-6-1");

        esLaMisma(anillo.alternarAnillos(), "Oc1ccccc1");
    }

    @Test
    void sabeCuandoNoEsUnaMoleculaPosible() {
        assertThat(boceto(List.of("C", "O", "C", "C"), "0-1-1", "1-2-1", "1-3-1").esPosible()).isFalse();
        assertThat(boceto(List.of("C", "C", "C"), "0-1-1").esPosible()).isFalse();
        assertThat(boceto(List.of("C", "C", "C"), "0-1-1", "1-2-3").esPosible()).isTrue();
    }

    @Test
    void escribeElArchivoParaElEditorConLaVerticalHaciaArriba() {
        Boceto b = new Boceto(List.of(new Boceto.Atomo("C", 0, 0, 1), new Boceto.Atomo("Cl", 0, 40, 1)),
                List.of(new Boceto.Enlace(0, 1, 1, 1)));

        assertThat(b.mol().lines().toList()).contains(
                "  2  1  0  0  0  0  0  0  0  0999 V2000",
                "    0.0000   -1.5000    0.0000 Cl  0  0  0  0  0  0  0  0  0  0  0  0",
                "  1  2  1  0  0  0  0");
    }
}

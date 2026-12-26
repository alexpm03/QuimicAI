package com.iaimagenes.backend.prediccion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatalogoCompuestosTest {

    @TempDir
    Path carpeta;

    private CatalogoCompuestos catalogo;

    @BeforeEach
    void crearCatalogo() throws Exception {
        Path csv = carpeta.resolve("compuestos.csv");
        Files.writeString(csv, """
                clave;nombre;cid;formula;smiles;iupac_en;iupac_es
                acido_acetico;Ácido acético;176;C2H4O2;CC(=O)O;acetic acid;ácido acético

                etanol;Etanol;702;C2H6O;CCO;ethanol;
                """);
        catalogo = new CatalogoCompuestos(csv.toString());
    }

    @Test
    void saltaLaCabeceraYLasLineasVacias() {
        assertEquals(2, catalogo.todos().size());
    }

    @Test
    void prefiereElNombreIupacEnEspanol() {
        assertEquals("ácido acético", catalogo.buscar("acido_acetico").iupac());
        assertEquals("ethanol", catalogo.buscar("etanol").iupac());
    }

    @Test
    void unaClaveDesconocidaSeDevuelveTalCual() {
        assertEquals("histamina", catalogo.buscar("histamina").nombre());
    }
}

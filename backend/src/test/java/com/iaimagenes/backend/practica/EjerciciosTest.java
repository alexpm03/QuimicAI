package com.iaimagenes.backend.practica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.iaimagenes.backend.practica.CatalogoEjercicios.Ejercicio;

import uk.ac.cam.ch.wwmm.opsin.NameToStructure;

/** Un ejercicio mal escrito enseñaría química equivocada: cada uno se verifica con un programa independiente. */
class EjerciciosTest {

    private static final Corrector CORRECTOR = new Corrector();

    static List<Ejercicio> ejercicios() throws Exception {
        return new CatalogoEjercicios("../datos/ejercicios.csv").todos();
    }

    @ParameterizedTest
    @MethodSource("ejercicios")
    void elNombreYLaMoleculaCoinciden(Ejercicio ejercicio) throws Exception {
        String segunOpsin = NameToStructure.getInstance().parseToSmiles(ejercicio.nombreIngles());

        assertEquals(CORRECTOR.canonico(segunOpsin), CORRECTOR.canonico(ejercicio.smiles()));
        assertTrue(CORRECTOR.corregir(segunOpsin, ejercicio.smiles()).correcta());
    }

    @Test
    void noHayMoleculasRepetidas() throws Exception {
        Map<String, String> vistas = new HashMap<>();
        for (Ejercicio ejercicio : ejercicios()) {
            String anterior = vistas.put(CORRECTOR.canonico(ejercicio.smiles()), ejercicio.clave());
            assertEquals(null, anterior, ejercicio.clave() + " repite " + anterior);
        }
    }
}

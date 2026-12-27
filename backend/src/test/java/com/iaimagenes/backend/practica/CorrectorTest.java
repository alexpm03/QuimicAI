package com.iaimagenes.backend.practica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.iaimagenes.backend.practica.Corrector.Correccion;
import com.iaimagenes.backend.practica.Corrector.Fallo;

class CorrectorTest {

    private final Corrector corrector = new Corrector();

    @ParameterizedTest
    @CsvSource({
            "C(O)(C)C,             CC(O)C",      // empezando por otro átomo
            "CC1=CC=CC=C1C,        Cc1ccccc1C",  // las dos formas de Kekulé del mismo anillo
            "CC1=C(C)C=CC=C1,      Cc1ccccc1C",
            "C/C=C/C,              CC=CC",       // la estereoquímica no cuenta
            "[H]OC([H])([H])C,     CCO",         // con hidrógenos dibujados
    })
    void daIgualComoSeDibuje(String respuesta, String solucion) {
        assertTrue(corrector.corregir(respuesta, solucion).correcta());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''              | CCO     | NO_VALIDA       | Dibuja la molécula antes de comprobarla.",
            "CC.O            | CCO     | NO_VALIDA       | Hay piezas sueltas: la molécula tiene que ser una sola.",
            "CC(C)(C)(C)C    | CCO     | NO_VALIDA       | Hay un carbono con 5 enlaces, y como mucho puede formar 4.",
            "CCCO            | CCO     | ATOMOS          | Te sobra: 1 carbono.",
            "CC              | CCCCO   | ATOMOS          | Te falta: 2 carbonos y 1 oxígeno.",
            "CCN             | CCO     | ATOMOS          | Te falta: 1 oxígeno. Y te sobra: 1 nitrógeno.",
            "CCCC            | CC=CC   | ENLACES         | Los átomos están bien, pero te falta algún enlace doble o triple, o cerrar un anillo.",
            "C=CC=C          | CC=CC   | ENLACES         | Los átomos están bien, pero te sobra algún enlace doble o triple, o un anillo.",
            "COC             | CCO     | GRUPO_FUNCIONAL | La fórmula molecular es la misma, pero es un isómero: has dibujado un éter y el nombre pide un alcohol.",
            "CCC=O           | CC(C)=O | GRUPO_FUNCIONAL | La fórmula molecular es la misma, pero es un isómero: has dibujado un aldehído y el nombre pide una cetona.",
            "COC=O           | CC(O)=O | GRUPO_FUNCIONAL | La fórmula molecular es la misma, pero es un isómero: has dibujado un éster y el nombre pide un ácido carboxílico.",
            "CCCO            | CC(O)C  | POSICION        | La fórmula molecular es la misma, pero es un isómero: revisa la longitud de la cadena principal y la posición de cada grupo.",
    })
    void explicaElFallo(String respuesta, String solucion, Fallo fallo, String mensaje) {
        Correccion correccion = corrector.corregir(respuesta, solucion);

        assertEquals(mensaje, correccion.mensaje());
        assertEquals(fallo, correccion.fallo());
    }

    @Test
    void unTextoCualquieraNoRompeNada() {
        assertEquals(Fallo.NO_VALIDA, corrector.corregir("C1CC(", "CCO").fallo());
    }
}

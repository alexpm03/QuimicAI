package com.iaimagenes.backend.practica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RepasoTest {

    private static final Instant HOY = Instant.parse("2027-01-10T10:00:00Z");

    @Test
    void cadaAciertoATiempoEspaciaMasElRepaso() {
        Repaso repaso = new Repaso(1L, "propano", HOY);

        repaso.anotar(true, HOY);
        assertEquals(HOY.plus(Duration.ofDays(1)), repaso.proximo());
        repaso.anotar(true, HOY.plus(Duration.ofDays(1)));
        assertEquals(HOY.plus(Duration.ofDays(1 + 3)), repaso.proximo());
        assertFalse(repaso.dominado());
        repaso.anotar(true, HOY.plus(Duration.ofDays(4)));
        assertTrue(repaso.dominado());
    }

    @Test
    void unFalloLoDevuelveALaPrimeraCaja() {
        Repaso repaso = new Repaso(1L, "propano", HOY);
        repaso.anotar(true, HOY);

        repaso.anotar(false, HOY.plus(Duration.ofDays(1)));

        assertEquals(1, repaso.caja());
    }

    @Test
    void corregirUnFalloAlMomentoNoSubeDeCaja() {
        Repaso repaso = new Repaso(1L, "propano", HOY);
        repaso.anotar(false, HOY);

        repaso.anotar(true, HOY.plusSeconds(30));

        assertEquals(1, repaso.caja());
        assertTrue(repaso.toca(HOY.plus(Duration.ofMinutes(10))));
    }
}

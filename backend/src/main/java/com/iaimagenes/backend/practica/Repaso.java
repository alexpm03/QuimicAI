package com.iaimagenes.backend.practica;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * Repaso espaciado con el método de las cajas de Leitner. Cada acierto sube el ejercicio una caja y retrasa
 * la próxima vez que sale; cada fallo lo devuelve a la primera. Así se repite más lo que peor se sabe.
 */
@Entity
public class Repaso {

    /** Días hasta el siguiente repaso al llegar a cada caja (la 1 es la posición 0). */
    private static final int[] DIAS = {0, 1, 3, 7, 21};
    public static final int CAJA_DOMINADO = 4;
    private static final Duration ESPERA_TRAS_FALLO = Duration.ofMinutes(10);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long usuarioId;
    private String ejercicio;
    private int caja;
    private Instant proximo;

    protected Repaso() {}

    /** Un ejercicio que se responde por primera vez: está en la caja 1 y ya toca. */
    public Repaso(Long usuarioId, String ejercicio, Instant ahora) {
        this.usuarioId = usuarioId;
        this.ejercicio = ejercicio;
        this.caja = 1;
        this.proximo = ahora;
    }

    public void anotar(boolean correcto, Instant ahora) {
        if (!correcto) {
            caja = 1;
            proximo = ahora.plus(ESPERA_TRAS_FALLO);
        } else if (toca(ahora)) {
            caja = Math.min(caja + 1, DIAS.length);
            proximo = ahora.plus(Duration.ofDays(DIAS[caja - 1]));
        }
        // Acertar antes de tiempo (por ejemplo, corregir un fallo al momento) no cuenta: aún no demuestra memoria
    }

    public boolean toca(Instant ahora) {
        return !proximo.isAfter(ahora);
    }

    public boolean dominado() {
        return caja >= CAJA_DOMINADO;
    }

    public String ejercicio() {
        return ejercicio;
    }

    public int caja() {
        return caja;
    }

    public Instant proximo() {
        return proximo;
    }
}

package com.iaimagenes.backend.practica;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Una respuesta de un usuario con cuenta. */
@Entity
public class Intento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long usuarioId;
    private String ejercicio;
    private boolean correcto;
    private Instant momento;

    protected Intento() {}

    public Intento(Long usuarioId, String ejercicio, boolean correcto, Instant momento) {
        this.usuarioId = usuarioId;
        this.ejercicio = ejercicio;
        this.correcto = correcto;
        this.momento = momento;
    }
}

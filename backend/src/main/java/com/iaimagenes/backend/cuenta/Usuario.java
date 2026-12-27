package com.iaimagenes.backend.cuenta;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String email;
    private String nombre;
    private String claveHash;
    private Instant creado;

    protected Usuario() {}

    public Usuario(String email, String nombre, String claveHash, Instant creado) {
        this.email = email;
        this.nombre = nombre;
        this.claveHash = claveHash;
        this.creado = creado;
    }

    public Long id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String nombre() {
        return nombre;
    }

    public String claveHash() {
        return claveHash;
    }
}

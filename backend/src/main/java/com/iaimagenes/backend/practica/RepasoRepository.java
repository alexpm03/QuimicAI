package com.iaimagenes.backend.practica;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RepasoRepository extends JpaRepository<Repaso, Long> {

    List<Repaso> findByUsuarioId(Long usuarioId);

    Optional<Repaso> findByUsuarioIdAndEjercicio(Long usuarioId, String ejercicio);
}

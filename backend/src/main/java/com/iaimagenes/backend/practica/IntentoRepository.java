package com.iaimagenes.backend.practica;

import org.springframework.data.jpa.repository.JpaRepository;

public interface IntentoRepository extends JpaRepository<Intento, Long> {

    long countByUsuarioId(Long usuarioId);

    long countByUsuarioIdAndCorrectoTrue(Long usuarioId);
}

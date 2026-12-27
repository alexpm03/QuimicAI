package com.iaimagenes.backend.cuenta;

import java.time.Clock;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Alta de cuentas y búsqueda del usuario al iniciar sesión. El email se guarda siempre en minúsculas. */
@Service
public class CuentaService implements UserDetailsService {

    /** Ya hay una cuenta con ese email. */
    public static class EmailEnUso extends RuntimeException {
        public EmailEnUso() {
            super("Ya hay una cuenta con ese email.");
        }
    }

    private final UsuarioRepository usuarios;
    private final PasswordEncoder codificador;
    private final Clock reloj;

    public CuentaService(UsuarioRepository usuarios, PasswordEncoder codificador, Clock reloj) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.reloj = reloj;
    }

    public Usuario registrar(String email, String nombre, String clave) {
        String normalizado = normalizar(email);
        if (usuarios.existsByEmail(normalizado)) {
            throw new EmailEnUso();
        }
        try {
            return usuarios.save(new Usuario(normalizado, nombre.trim(), codificador.encode(clave), reloj.instant()));
        } catch (DataIntegrityViolationException e) {
            // Dos altas a la vez con el mismo email: la segunda choca con la restricción UNIQUE
            throw new EmailEnUso();
        }
    }

    public Usuario buscar(String email) {
        return usuarios.findByEmail(normalizar(email))
                .orElseThrow(() -> new UsernameNotFoundException("No existe esa cuenta."));
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        Usuario usuario = buscar(email);
        return User.withUsername(usuario.email()).password(usuario.claveHash()).authorities("USUARIO").build();
    }

    private static String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}

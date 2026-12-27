package com.iaimagenes.backend.cuenta;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Entrar y salir los resuelve Spring Security (SeguridadConfig); aquí están el alta y "quién soy". */
@RestController
@RequestMapping("/api/cuenta")
public class CuentaController {

    // bcrypt solo mira los primeros 72 bytes de la contraseña
    public record Alta(
            @NotBlank(message = "Escribe tu email.") @Email(message = "Ese email no es válido.")
            @Size(max = 254, message = "Ese email es demasiado largo.") String email,
            @NotBlank(message = "Escribe tu nombre.") @Size(max = 60, message = "El nombre admite 60 caracteres.") String nombre,
            @NotBlank(message = "Escribe una contraseña.")
            @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.") String clave) {}

    /** nombre es null si no se ha entrado con ninguna cuenta. */
    public record Sesion(String nombre) {}

    private final CuentaService cuentas;

    public CuentaController(CuentaService cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping
    public Sesion sesion(Principal quien) {
        return new Sesion(quien == null ? null : cuentas.buscar(quien.getName()).nombre());
    }

    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public Sesion registrar(@Valid @RequestBody Alta alta) {
        return new Sesion(cuentas.registrar(alta.email(), alta.nombre(), alta.clave()).nombre());
    }

    @ExceptionHandler(CuentaService.EmailEnUso.class)
    public ResponseEntity<Map<String, String>> emailEnUso(CuentaService.EmailEnUso error) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", error.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> datosIncorrectos(MethodArgumentNotValidException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getFieldErrors().get(0).getDefaultMessage()));
    }
}

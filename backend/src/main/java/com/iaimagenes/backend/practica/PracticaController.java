package com.iaimagenes.backend.practica;

import java.security.Principal;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.iaimagenes.backend.cuenta.CuentaService;
import com.iaimagenes.backend.practica.CatalogoEjercicios.Ejercicio;
import com.iaimagenes.backend.practica.Corrector.Correccion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/practica")
public class PracticaController {

    /** Lo que ve el estudiante: sin la solución. */
    public record Pregunta(String clave, String tema, int nivel, String nombre) {}

    // El límite evita que alguien mande una molécula enorme: comparar moléculas cuesta más cuanto mayores son
    public record Respuesta(@NotNull(message = "Falta el dibujo.")
            @Size(max = 300, message = "Ese dibujo es demasiado grande.") String smiles) {}

    /** svg: el dibujo de la molécula pedida. */
    public record Solucion(String svg) {}

    private final PracticaService practica;
    private final CatalogoEjercicios catalogo;
    private final Dibujante dibujante;
    private final CuentaService cuentas;

    public PracticaController(PracticaService practica, CatalogoEjercicios catalogo, Dibujante dibujante,
            CuentaService cuentas) {
        this.practica = practica;
        this.catalogo = catalogo;
        this.dibujante = dibujante;
        this.cuentas = cuentas;
    }

    @GetMapping("/temas")
    public List<String> temas() {
        return catalogo.temas();
    }

    @GetMapping("/siguiente")
    public Pregunta siguiente(@RequestParam(required = false) String tema,
            @RequestParam(required = false) String anterior, Principal quien) {
        Ejercicio e = practica.siguiente(id(quien), tema, anterior);
        return new Pregunta(e.clave(), e.tema(), e.nivel(), e.nombre());
    }

    @PostMapping("/{clave}/respuesta")
    public Correccion responder(@PathVariable String clave, @Valid @RequestBody Respuesta respuesta, Principal quien) {
        return practica.responder(id(quien), buscar(clave), respuesta.smiles());
    }

    @PostMapping("/{clave}/solucion")
    public Solucion solucion(@PathVariable String clave, Principal quien) {
        Ejercicio ejercicio = buscar(clave);
        practica.rendirse(id(quien), ejercicio);
        return new Solucion(dibujante.svg(ejercicio.smiles()));
    }

    /** Solo con cuenta (SeguridadConfig). */
    @GetMapping("/progreso")
    public PracticaService.Progreso progreso(Principal quien) {
        return practica.progreso(id(quien));
    }

    private Long id(Principal quien) {
        return quien == null ? null : cuentas.buscar(quien.getName()).id();
    }

    private Ejercicio buscar(String clave) {
        return catalogo.buscar(clave)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe ese ejercicio."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> peticionIncorrecta(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> datosIncorrectos(MethodArgumentNotValidException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getFieldErrors().get(0).getDefaultMessage()));
    }
}

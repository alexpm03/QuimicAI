package com.iaimagenes.backend.lectura;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.iaimagenes.backend.prediccion.LecturaImagen;

@RestController
@RequestMapping("/api/lectura")
public class LecturaController {

    /** x e y van de 0 a 1 respecto a la foto, para poder pintarlos encima a cualquier tamaño. */
    public record Punto(String simbolo, double x, double y) {}

    /** mol: la molécula leída, para abrirla en el editor. segura: false si conviene repasarla con cuidado. */
    public record Respuesta(String mol, boolean segura, List<Punto> atomos, List<Raya> enlaces) {}

    public record Raya(int a, int b, int orden) {}

    // En las fotos de ensayo, por debajo de este acuerdo entre miradas se falla mucho más
    private static final double ACUERDO_SEGURO = 0.8;

    private final LectorMoleculas lector;

    public LecturaController(LectorMoleculas lector) {
        this.lector = lector;
    }

    @PostMapping
    public Respuesta leer(@RequestParam("foto") MultipartFile archivo) throws Exception {
        if (archivo.isEmpty()) {
            throw new IllegalArgumentException("No se ha enviado ninguna foto.");
        }
        BufferedImage foto = LecturaImagen.leer(archivo.getBytes());
        LectorMoleculas.Lectura lectura = lector.leer(foto);
        Boceto b = lectura.boceto();
        if (b.enlaces().isEmpty()) {
            throw new IllegalArgumentException(
                    "No encuentro ninguna molécula en la foto. Prueba más cerca, con buena luz y solo la fórmula en la hoja.");
        }
        return new Respuesta(b.mol(), lectura.acuerdo() >= ACUERDO_SEGURO,
                b.atomos().stream().map(a -> new Punto(a.simbolo(), a.x() / foto.getWidth(), a.y() / foto.getHeight())).toList(),
                b.enlaces().stream().map(e -> new Raya(e.a(), e.b(), e.orden())).toList());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> peticionIncorrecta(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
    }
}

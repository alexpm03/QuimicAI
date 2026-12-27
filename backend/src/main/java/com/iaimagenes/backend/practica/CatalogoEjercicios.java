package com.iaimagenes.backend.practica;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Los ejercicios de formulación, leídos al arrancar de datos/ejercicios.csv y ordenados por tema y nivel. */
@Service
public class CatalogoEjercicios {

    /** nombreIngles solo se usa en las pruebas, para verificar con OPSIN que el nombre y el SMILES coinciden. */
    public record Ejercicio(String clave, String tema, int nivel, String nombre, String nombreIngles, String smiles) {}

    private final List<Ejercicio> ejercicios;
    private final Map<String, Ejercicio> porClave;

    public CatalogoEjercicios(@Value("${datos.ejercicios}") String ruta) throws IOException {
        ejercicios = Files.readAllLines(Path.of(ruta), StandardCharsets.UTF_8).stream()
                .skip(1)
                .filter(linea -> !linea.isBlank())
                .map(linea -> linea.split(";"))
                .map(c -> new Ejercicio(c[0], c[1], Integer.parseInt(c[2]), c[3], c[4], c[5]))
                .toList();
        porClave = ejercicios.stream().collect(Collectors.toMap(Ejercicio::clave, Function.identity()));
    }

    public List<Ejercicio> todos() {
        return ejercicios;
    }

    /** Los de un tema, o todos si tema es null. */
    public List<Ejercicio> deTema(String tema) {
        return tema == null ? ejercicios : ejercicios.stream().filter(e -> e.tema().equals(tema)).toList();
    }

    public List<String> temas() {
        return ejercicios.stream().map(Ejercicio::tema).distinct().toList();
    }

    public Optional<Ejercicio> buscar(String clave) {
        return Optional.ofNullable(porClave.get(clave));
    }
}

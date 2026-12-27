package com.iaimagenes.backend.practica;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.iaimagenes.backend.practica.CatalogoEjercicios.Ejercicio;
import com.iaimagenes.backend.practica.Corrector.Correccion;

/** Elige qué ejercicio toca, corrige y guarda el progreso. usuarioId es null si se practica sin cuenta. */
@Service
public class PracticaService {

    /** practicados y dominados son ejercicios distintos; pendientes, los que toca repasar ahora. */
    public record Tema(String tema, int total, int practicados, int dominados, int pendientes) {}

    public record Progreso(long respuestas, long aciertos, List<Tema> temas) {}

    private final CatalogoEjercicios catalogo;
    private final Corrector corrector;
    private final IntentoRepository intentos;
    private final RepasoRepository repasos;
    private final Clock reloj;

    public PracticaService(CatalogoEjercicios catalogo, Corrector corrector, IntentoRepository intentos,
            RepasoRepository repasos, Clock reloj) {
        this.catalogo = catalogo;
        this.corrector = corrector;
        this.intentos = intentos;
        this.repasos = repasos;
        this.reloj = reloj;
    }

    /**
     * Con cuenta: primero los repasos que ya tocan (el más atrasado antes), después los nuevos de menor a mayor
     * nivel y, si no queda ninguno, el que antes vaya a tocar. Sin cuenta: uno al azar
     * (el primero, de nivel básico).
     *
     * @param tema     null para todos
     * @param anterior el que se acaba de ver, para no repetirlo seguido; puede ser null
     */
    @Transactional(readOnly = true)
    public Ejercicio siguiente(Long usuarioId, String tema, String anterior) {
        List<Ejercicio> candidatos = catalogo.deTema(tema);
        if (candidatos.isEmpty()) {
            throw new IllegalArgumentException("No existe ese tema.");
        }
        List<Ejercicio> sinElAnterior = candidatos.stream().filter(e -> !e.clave().equals(anterior)).toList();
        if (!sinElAnterior.isEmpty()) {
            candidatos = sinElAnterior;
        }
        if (usuarioId == null) {
            // La primera, fácil: quien entra a probar no debería empezar por la más difícil
            return alAzar(anterior == null ? delNivelMasBajo(candidatos) : candidatos);
        }

        Instant ahora = reloj.instant();
        Map<String, Repaso> vistos = porEjercicio(usuarioId);
        Comparator<Ejercicio> porFecha = Comparator.comparing(e -> vistos.get(e.clave()).proximo());
        List<Ejercicio> nuevos = candidatos.stream().filter(e -> !vistos.containsKey(e.clave())).toList();
        Optional<Ejercicio> pendiente = candidatos.stream()
                .filter(e -> vistos.containsKey(e.clave()) && vistos.get(e.clave()).toca(ahora))
                .min(porFecha);
        if (pendiente.isPresent()) {
            return pendiente.get();
        }
        return nuevos.isEmpty() ? candidatos.stream().min(porFecha).orElseThrow() : alAzar(delNivelMasBajo(nuevos));
    }

    @Transactional
    public Correccion responder(Long usuarioId, Ejercicio ejercicio, String smiles) {
        Correccion correccion = corrector.corregir(smiles, ejercicio.smiles());
        // Un dibujo a medias no dice nada de lo que sabe el estudiante: no se apunta
        if (correccion.fallo() != Corrector.Fallo.NO_VALIDA) {
            anotar(usuarioId, ejercicio, correccion.correcta());
        }
        return correccion;
    }

    /** Pedir la solución cuenta como un fallo: el ejercicio volverá a salir pronto. */
    @Transactional
    public void rendirse(Long usuarioId, Ejercicio ejercicio) {
        anotar(usuarioId, ejercicio, false);
    }

    @Transactional(readOnly = true)
    public Progreso progreso(Long usuarioId) {
        Instant ahora = reloj.instant();
        Map<String, Repaso> vistos = porEjercicio(usuarioId);
        List<Tema> temas = catalogo.temas().stream().map(tema -> {
            List<Ejercicio> todos = catalogo.deTema(tema);
            List<Repaso> practicados = todos.stream().map(e -> vistos.get(e.clave())).filter(r -> r != null).toList();
            return new Tema(tema, todos.size(), practicados.size(),
                    (int) practicados.stream().filter(Repaso::dominado).count(),
                    (int) practicados.stream().filter(r -> r.toca(ahora)).count());
        }).toList();
        return new Progreso(intentos.countByUsuarioId(usuarioId), intentos.countByUsuarioIdAndCorrectoTrue(usuarioId), temas);
    }

    private void anotar(Long usuarioId, Ejercicio ejercicio, boolean correcto) {
        if (usuarioId == null) {
            return;
        }
        Instant ahora = reloj.instant();
        intentos.save(new Intento(usuarioId, ejercicio.clave(), correcto, ahora));
        Repaso repaso = repasos.findByUsuarioIdAndEjercicio(usuarioId, ejercicio.clave())
                .orElseGet(() -> new Repaso(usuarioId, ejercicio.clave(), ahora));
        repaso.anotar(correcto, ahora);
        repasos.save(repaso);
    }

    private Map<String, Repaso> porEjercicio(Long usuarioId) {
        return repasos.findByUsuarioId(usuarioId).stream()
                .collect(Collectors.toMap(Repaso::ejercicio, Function.identity()));
    }

    private static List<Ejercicio> delNivelMasBajo(List<Ejercicio> ejercicios) {
        int nivel = ejercicios.stream().mapToInt(Ejercicio::nivel).min().orElseThrow();
        return ejercicios.stream().filter(e -> e.nivel() == nivel).toList();
    }

    private static Ejercicio alAzar(List<Ejercicio> ejercicios) {
        return ejercicios.get(ThreadLocalRandom.current().nextInt(ejercicios.size()));
    }
}

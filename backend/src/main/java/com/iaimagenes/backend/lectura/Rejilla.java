package com.iaimagenes.backend.lectura;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lo que contesta la red para una imagen: 23 canales de 64 x 64 (reconocedor/red.py explica cada uno).
 * Aquí se pasa a átomos y enlaces, igual que grafo() en reconocedor/leer.py.
 */
final class Rejilla {

    static final int M = 64;
    static final int CANALES = 23;
    private static final String[] CLASES = {"C", "O", "N", "F", "Cl", "Br", "I", "H", "CO", "CHO", "COOH"};
    private static final int PASO = 4;
    private static final double MINIMO = 0.35;
    private static final int ENLACE = 1 + CLASES.length + 2;

    private record Celda(int x, int y, double valor) {}

    private final float[] datos;
    private final int inicio;

    /** inicio: dónde empieza esta imagen dentro de la respuesta, que trae varias seguidas. */
    Rejilla(float[] datos, int inicio) {
        this.datos = datos;
        this.inicio = inicio;
    }

    Boceto leer() {
        List<Boceto.Atomo> atomos = new ArrayList<>();
        for (Celda c : picos(0)) {
            double x = (c.x() + valor(1 + CLASES.length, c)) * PASO;
            double y = (c.y() + valor(2 + CLASES.length, c)) * PASO;
            // Dos marcas tan juntas son el mismo átomo; se queda la más segura, que va antes
            if (atomos.stream().allMatch(a -> Math.hypot(a.x() - x, a.y() - y) > 6)) {
                atomos.add(new Boceto.Atomo(CLASES[mejor(1, CLASES.length, c)], x, y, c.valor()));
            }
        }
        Map<List<Integer>, Boceto.Enlace> enlaces = new HashMap<>();
        for (Celda c : atomos.size() < 2 ? List.<Celda>of() : picos(ENLACE)) {
            int orden = mejor(ENLACE + 1, 4, c) + 1;
            double x = (c.x() + valor(ENLACE + 5, c)) * PASO;
            double y = (c.y() + valor(ENLACE + 6, c)) * PASO;
            double vx = valor(ENLACE + 7, c) * PASO * 8;
            double vy = valor(ENLACE + 8, c) * PASO * 8;
            int i = masCercano(atomos, x + vx, y + vy);
            int j = masCercano(atomos, x - vx, y - vy);
            double lejos = Math.max(distancia(atomos.get(i), x + vx, y + vy), distancia(atomos.get(j), x - vx, y - vy));
            if (i != j && lejos <= Math.max(9, 0.33 * 2 * Math.hypot(vx, vy))) {
                enlaces.putIfAbsent(List.of(Math.min(i, j), Math.max(i, j)),
                        new Boceto.Enlace(Math.min(i, j), Math.max(i, j), orden, c.valor()));
            }
        }
        return new Boceto(atomos, List.copyOf(enlaces.values()));
    }

    /** Las celdas que superan el mínimo y a todas sus vecinas, de más a menos segura. */
    private List<Celda> picos(int canal) {
        List<Celda> picos = new ArrayList<>();
        for (int y = 0; y < M; y++) {
            for (int x = 0; x < M; x++) {
                float v = bruto(canal, x, y);
                double seguridad = 1 / (1 + Math.exp(-v));
                if (seguridad >= MINIMO && esMaximo(canal, x, y, v)) {
                    picos.add(new Celda(x, y, seguridad));
                }
            }
        }
        picos.sort(Comparator.comparingDouble(Celda::valor).reversed());
        return picos;
    }

    private boolean esMaximo(int canal, int x, int y, float v) {
        for (int b = Math.max(0, y - 1); b <= Math.min(M - 1, y + 1); b++) {
            for (int a = Math.max(0, x - 1); a <= Math.min(M - 1, x + 1); a++) {
                if (bruto(canal, a, b) > v) {
                    return false;
                }
            }
        }
        return true;
    }

    private int mejor(int desde, int cuantos, Celda c) {
        int mejor = 0;
        for (int k = 1; k < cuantos; k++) {
            if (valor(desde + k, c) > valor(desde + mejor, c)) {
                mejor = k;
            }
        }
        return mejor;
    }

    private float valor(int canal, Celda c) {
        return bruto(canal, c.x(), c.y());
    }

    private float bruto(int canal, int x, int y) {
        return datos[inicio + (canal * M + y) * M + x];
    }

    private static int masCercano(List<Boceto.Atomo> atomos, double x, double y) {
        int mejor = 0;
        for (int i = 1; i < atomos.size(); i++) {
            if (distancia(atomos.get(i), x, y) < distancia(atomos.get(mejor), x, y)) {
                mejor = i;
            }
        }
        return mejor;
    }

    private static double distancia(Boceto.Atomo a, double x, double y) {
        return Math.hypot(a.x() - x, a.y() - y);
    }
}

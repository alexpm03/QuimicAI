package com.iaimagenes.backend.lectura;

import java.awt.image.BufferedImage;
import java.util.Arrays;

/**
 * La foto en gris, y cómo se prepara un trozo de ella para la red.
 * Hace lo mismo que limpiar() y encuadrar() en reconocedor/: la red solo acierta si ve las imágenes
 * preparadas igual que cuando aprendió.
 */
final class Foto {

    static final int LADO = 256;
    /** Media anchura del cuadrado de alrededor con el que se compara cada píxel. */
    private static final int RADIO_FONDO = 20;

    /** El cuadrado de la foto que mira la red: su centro, su lado y cuánto se gira, en grados. */
    record Encuadre(double cx, double cy, double lado, double giro) {

        /** De un punto de la imagen de 256 x 256 al mismo punto en la foto. */
        double[] aFoto(double x, double y) {
            double k = lado / LADO;
            double a = Math.toRadians(giro);
            double dx = (x - LADO / 2.0) * k;
            double dy = (y - LADO / 2.0) * k;
            return new double[] {cx + Math.cos(a) * dx + Math.sin(a) * dy, cy - Math.sin(a) * dx + Math.cos(a) * dy};
        }
    }

    final int ancho;
    final int alto;
    private final float[] gris;
    private final float papel;

    Foto(BufferedImage imagen) {
        this(aGris(imagen), imagen.getWidth(), imagen.getHeight(), null);
    }

    private Foto(float[] gris, int ancho, int alto, Float papel) {
        this.gris = gris;
        this.ancho = ancho;
        this.alto = alto;
        this.papel = papel == null ? mediana() : papel;
    }

    private static float[] aGris(BufferedImage imagen) {
        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        int[] rgb = imagen.getRGB(0, 0, ancho, alto, null, 0, ancho);
        float[] gris = new float[rgb.length];
        for (int i = 0; i < rgb.length; i++) {
            gris[i] = 0.299f * (rgb[i] >> 16 & 255) + 0.587f * (rgb[i] >> 8 & 255) + 0.114f * (rgb[i] & 255);
        }
        return gris;
    }

    /** El tono del papel. Basta con mirar uno de cada cuatro píxeles en cada dirección. */
    private float mediana() {
        float[] muestra = new float[((alto + 3) / 4) * ((ancho + 3) / 4)];
        int n = 0;
        for (int y = 0; y < alto; y += 4) {
            for (int x = 0; x < ancho; x += 4) {
                muestra[n++] = gris[y * ancho + x];
            }
        }
        Arrays.sort(muestra);
        return (muestra[(n - 1) / 2] + muestra[n / 2]) / 2;
    }

    /** El trozo de foto a 256 x 256 y limpio: 0 es papel y 1 es tinta. */
    float[] mirar(Encuadre e) {
        double escala = LADO / e.lado();
        if (escala < 0.7) {
            // Primero se reduce la foto entera promediando, para no saltarse los trazos finos
            double f = escala / 0.7;
            Foto menor = reducir(f);
            return menor.mirar(new Encuadre(e.cx() * f, e.cy() * f, LADO / 0.7, e.giro()));
        }
        return limpiar(recortar(e));
    }

    private float[] recortar(Encuadre e) {
        float[] trozo = new float[LADO * LADO];
        for (int y = 0; y < LADO; y++) {
            for (int x = 0; x < LADO; x++) {
                double[] p = e.aFoto(x, y);
                int x0 = (int) Math.floor(p[0]);
                int y0 = (int) Math.floor(p[1]);
                float u = (float) (p[0] - x0);
                float v = (float) (p[1] - y0);
                trozo[y * LADO + x] = (1 - v) * ((1 - u) * en(x0, y0) + u * en(x0 + 1, y0))
                        + v * ((1 - u) * en(x0, y0 + 1) + u * en(x0 + 1, y0 + 1));
            }
        }
        return trozo;
    }

    private float en(int x, int y) {
        return x < 0 || y < 0 || x >= ancho || y >= alto ? papel : gris[y * ancho + x];
    }

    private Foto reducir(double f) {
        int nuevoAncho = Math.max(1, (int) Math.rint(ancho * f));
        int nuevoAlto = Math.max(1, (int) Math.rint(alto * f));
        float[] filas = new float[nuevoAncho * alto];
        promediar(gris, ancho, alto, 1, ancho, filas, nuevoAncho, 1, nuevoAncho);
        float[] reducida = new float[nuevoAncho * nuevoAlto];
        promediar(filas, alto, nuevoAncho, nuevoAncho, 1, reducida, nuevoAlto, nuevoAncho, 1);
        return new Foto(reducida, nuevoAncho, nuevoAlto, papel);
    }

    /** Reduce una dirección: cada píxel nuevo es la media de los que tapa, contando las fracciones. */
    private static void promediar(float[] de, int largo, int lineas, int paso, int pasoLinea,
            float[] a, int nuevoLargo, int nuevoPaso, int nuevoPasoLinea) {
        double k = (double) largo / nuevoLargo;
        for (int i = 0; i < nuevoLargo; i++) {
            double desde = i * k;
            double hasta = Math.min(largo, desde + k);
            for (int linea = 0; linea < lineas; linea++) {
                double suma = 0;
                for (int j = (int) desde; j < hasta; j++) {
                    suma += de[linea * pasoLinea + j * paso] * (Math.min(j + 1, hasta) - Math.max(j, desde));
                }
                a[linea * nuevoPasoLinea + i * nuevoPaso] = (float) (suma / (hasta - desde));
            }
        }
    }

    /** Divide cada píxel por la media de los de alrededor, que quita las sombras, y deja la tinta entre 0 y 1. */
    private static float[] limpiar(float[] trozo) {
        float[] fondo = mediaAlrededor(mediaAlrededor(trozo, 1, LADO), LADO, 1);
        float[] tinta = new float[trozo.length];
        for (int i = 0; i < tinta.length; i++) {
            tinta[i] = Math.clamp(1 - trozo[i] / Math.max(fondo[i], 1), 0f, 1f);
        }
        float[] orden = tinta.clone();
        Arrays.sort(orden);
        float tope = Math.max(0.12f, orden[(int) (0.99 * (orden.length - 1))]);
        for (int i = 0; i < tinta.length; i++) {
            tinta[i] = Math.min(tinta[i] / tope, 1);
        }
        return tinta;
    }

    private static float[] mediaAlrededor(float[] de, int paso, int pasoLinea) {
        float[] a = new float[de.length];
        for (int linea = 0; linea < LADO; linea++) {
            int base = linea * pasoLinea;
            double suma = 0;
            for (int j = -RADIO_FONDO; j <= RADIO_FONDO; j++) {
                suma += de[base + Math.clamp(j, 0, LADO - 1) * paso];
            }
            for (int i = 0; i < LADO; i++) {
                a[base + i * paso] = (float) (suma / (2 * RADIO_FONDO + 1));
                suma += de[base + Math.min(i + 1 + RADIO_FONDO, LADO - 1) * paso]
                        - de[base + Math.max(i - RADIO_FONDO, 0) * paso];
            }
        }
        return a;
    }
}

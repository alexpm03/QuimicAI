package com.iaimagenes.backend.lectura;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.openscience.cdk.exception.CDKException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.iaimagenes.backend.practica.Corrector;

import ai.djl.MalformedModelException;
import ai.djl.Model;
import ai.djl.inference.Predictor;
import ai.djl.ndarray.NDList;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.translate.NoopTranslator;
import ai.djl.translate.TranslateException;

/**
 * Lee una molécula dibujada a mano. La red no elige de una lista: marca dónde ve cada átomo y cada enlace, así que
 * también entiende las respuestas equivocadas, que son las que hay que corregir.
 *
 * Mira la foto entera, busca la molécula y la vuelve a mirar de cerca varias veces, con distinto tamaño y giro.
 * Se queda la molécula en la que coinciden más miradas. Se entrena en Python (carpeta reconocedor/).
 */
@Service
public class LectorMoleculas implements AutoCloseable {

    /** boceto en coordenadas de la foto; acuerdo: qué parte de las miradas ha leído la misma molécula. */
    record Lectura(Boceto boceto, double acuerdo) {}

    /** Cuánto ocupa la molécula en cada mirada y cuánto se gira. */
    private static final double[][] MIRADAS = {{0.86, 0}, {0.74, 0}, {0.62, 0}, {0.80, 7}, {0.80, -7}};

    private final Model modelo;
    private final Corrector corrector;

    public LectorMoleculas(@Value("${lectura.ruta}") String ruta, Corrector corrector)
            throws IOException, MalformedModelException {
        this.corrector = corrector;
        modelo = Model.newInstance("lectora", "PyTorch");
        modelo.load(Path.of(ruta), "lectora");
    }

    Lectura leer(BufferedImage imagen) throws TranslateException {
        Foto foto = new Foto(imagen);
        double mayor = Math.max(foto.ancho, foto.alto);
        List<Foto.Encuadre> encuadres = new ArrayList<>();
        encuadres.add(new Foto.Encuadre(foto.ancho / 2.0, foto.alto / 2.0, 1.04 * mayor, 0));
        List<Boceto> bocetos = new ArrayList<>(mirar(foto, encuadres));
        Boceto primero = bocetos.get(0);
        if (primero.atomos().size() >= 2) {
            List<Foto.Encuadre> cerca = deCerca(primero, mayor);
            encuadres.addAll(cerca);
            bocetos.addAll(mirar(foto, cerca));
        }
        return elegir(bocetos);
    }

    private List<Boceto> mirar(Foto foto, List<Foto.Encuadre> encuadres) throws TranslateException {
        int pixeles = Foto.LADO * Foto.LADO;
        float[] entrada = new float[encuadres.size() * pixeles];
        for (int i = 0; i < encuadres.size(); i++) {
            System.arraycopy(foto.mirar(encuadres.get(i)), 0, entrada, i * pixeles, pixeles);
        }
        float[] salida;
        // Un Predictor no se puede usar desde dos peticiones a la vez: uno por lectura
        try (NDManager memoria = modelo.getNDManager().newSubManager();
                Predictor<NDList, NDList> red = modelo.newPredictor(new NoopTranslator())) {
            NDList imagenes = new NDList(memoria.create(entrada, new Shape(encuadres.size(), 1, Foto.LADO, Foto.LADO)));
            try (NDList respuesta = red.predict(imagenes)) {
                salida = respuesta.singletonOrThrow().toFloatArray();
            }
        }
        List<Boceto> bocetos = new ArrayList<>();
        for (int i = 0; i < encuadres.size(); i++) {
            Boceto b = new Rejilla(salida, i * Rejilla.CANALES * Rejilla.M * Rejilla.M).leer();
            Foto.Encuadre e = encuadres.get(i);
            List<Boceto.Atomo> enFoto = b.atomos().stream().map(a -> {
                double[] p = e.aFoto(a.x(), a.y());
                return new Boceto.Atomo(a.simbolo(), p[0], p[1], a.seguridad());
            }).toList();
            bocetos.add(new Boceto(enFoto, b.enlaces()));
        }
        return bocetos;
    }

    private static List<Foto.Encuadre> deCerca(Boceto b, double mayor) {
        double x0 = b.atomos().stream().mapToDouble(Boceto.Atomo::x).min().orElseThrow();
        double x1 = b.atomos().stream().mapToDouble(Boceto.Atomo::x).max().orElseThrow();
        double y0 = b.atomos().stream().mapToDouble(Boceto.Atomo::y).min().orElseThrow();
        double y1 = b.atomos().stream().mapToDouble(Boceto.Atomo::y).max().orElseThrow();
        // Los átomos están en el centro de sus letras: se deja sitio alrededor para verlas enteras
        double alrededor = b.enlaces().isEmpty() ? 0 : 0.9 * b.largoDeEnlace();
        double lado = Math.max(Math.max(x1 - x0, y1 - y0) + alrededor, 0.15 * mayor);
        List<Foto.Encuadre> encuadres = new ArrayList<>();
        for (double[] m : MIRADAS) {
            encuadres.add(new Foto.Encuadre((x0 + x1) / 2, (y0 + y1) / 2, lado / m[0], m[1]));
        }
        return encuadres;
    }

    /** La molécula más leída. Si ninguna lectura es una molécula posible, la más segura: quizá el fallo es del dibujo. */
    private Lectura elegir(List<Boceto> bocetos) {
        Map<String, List<Boceto>> votos = new HashMap<>();
        Boceto masSegura = null;
        for (Boceto leido : bocetos) {
            Boceto b = leido.separarGrupos().alternarAnillos();
            if (masSegura == null || b.seguridad() > masSegura.seguridad()) {
                masSegura = b;
            }
            if (b.esPosible()) {
                try {
                    votos.computeIfAbsent(corrector.canonico(b.smiles()), s -> new ArrayList<>()).add(b);
                } catch (CDKException e) {
                    // CDK no la entiende: esa mirada no vota
                }
            }
        }
        double mejor = 0;
        Lectura elegida = new Lectura(masSegura, 0);
        for (List<Boceto> iguales : votos.values()) {
            double puntos = iguales.stream().mapToDouble(b -> 0.5 + b.seguridad()).sum();
            if (puntos > mejor) {
                mejor = puntos;
                Boceto clara = iguales.stream().max((a, b) -> Double.compare(a.seguridad(), b.seguridad())).orElseThrow();
                elegida = new Lectura(clara, (double) iguales.size() / bocetos.size());
            }
        }
        return elegida;
    }

    @Override
    public void close() {
        modelo.close();
    }
}

package com.iaimagenes.backend.lectura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.iaimagenes.backend.practica.Corrector;

/** Con la red de verdad y fórmulas hechas a mano. Comprueba que todo encaja; el acierto lo mide reconocedor/medir.py. */
class LecturaIntegracionTest {

    private static final Corrector CORRECTOR = new Corrector();
    private static LectorMoleculas lector;
    private static MockMvc api;

    @BeforeAll
    static void cargar() throws Exception {
        lector = new LectorMoleculas("../modelo_lectora", CORRECTOR);
        api = MockMvcBuilders.standaloneSetup(new LecturaController(lector)).build();
    }

    @AfterAll
    static void cerrar() {
        lector.close();
    }

    private static BufferedImage foto(String nombre) throws IOException {
        try (InputStream entrada = LecturaIntegracionTest.class.getResourceAsStream("/formulas/" + nombre)) {
            BufferedImage original = ImageIO.read(entrada);
            BufferedImage foto = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D lienzo = foto.createGraphics();
            lienzo.drawImage(original, 0, 0, Color.WHITE, null);
            lienzo.dispose();
            return foto;
        }
    }

    private static void seLee(String nombre, String smiles) throws Exception {
        assertThat(CORRECTOR.canonico(lector.leer(foto(nombre)).boceto().smiles())).isEqualTo(CORRECTOR.canonico(smiles));
    }

    @Test
    void leeUnaCadenaRamificadaConSombras() throws Exception {
        seLee("metilbutano.png", "CCC(C)C");
    }

    @Test
    void leeLetrasYEnlacesDoblesYTriples() throws Exception {
        seLee("aldehido_nitrilo.png", "CC(C=O)C=CC#N");
    }

    @Test
    void atiendeVariasFotosALaVez() throws Exception {
        try (ExecutorService hilos = Executors.newFixedThreadPool(4)) {
            Callable<Void> lectura = () -> {
                seLee("aldehido_nitrilo.png", "CC(C=O)C=CC#N");
                return null;
            };
            for (Future<Void> f : hilos.invokeAll(List.of(lectura, lectura, lectura, lectura, lectura, lectura))) {
                f.get();
            }
        }
    }

    @Test
    void siNoHayMoleculaLoDice() throws Exception {
        BufferedImage hoja = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D lienzo = hoja.createGraphics();
        lienzo.setColor(new Color(225, 222, 215));
        lienzo.fillRect(0, 0, 400, 300);
        lienzo.dispose();
        ByteArrayOutputStream datos = new ByteArrayOutputStream();
        ImageIO.write(hoja, "png", datos);

        api.perform(multipart("/api/lectura").file(new MockMultipartFile("foto", datos.toByteArray())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("No encuentro ninguna molécula")));
    }
}

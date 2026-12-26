package com.iaimagenes.backend.prediccion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class LecturaImagenTest {

    private static byte[] png(int ancho, int alto, int tipo) throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(ancho, alto, tipo), "png", salida);
        return salida.toByteArray();
    }

    @Test
    void elFondoTransparentePasaABlanco() throws Exception {
        BufferedImage leida = LecturaImagen.leer(png(10, 10, BufferedImage.TYPE_INT_ARGB));

        assertEquals(0xFFFFFFFF, leida.getRGB(5, 5));
    }

    @Test
    void rechazaLasImagenesConMasPixelesDeLaCuenta() throws Exception {
        byte[] enorme = png(LecturaImagen.LADO_MAXIMO + 1, 1, BufferedImage.TYPE_INT_RGB);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> LecturaImagen.leer(enorme));
        assertTrue(error.getMessage().contains("máximo"), error.getMessage());
    }

    @Test
    void reduceLasGrandesSinDeformarlas() throws Exception {
        BufferedImage leida = LecturaImagen.leer(png(3000, 1500, BufferedImage.TYPE_INT_RGB));

        assertEquals(LecturaImagen.LADO_DE_TRABAJO, leida.getWidth());
        assertEquals(LecturaImagen.LADO_DE_TRABAJO / 2, leida.getHeight());
    }

    @Test
    void rechazaLoQueNoEsUnaImagen() {
        byte[] texto = "esto no es una imagen".getBytes(StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> LecturaImagen.leer(texto));
    }

    @Test
    void rechazaUnaImagenCortadaAMedias() throws Exception {
        byte[] entera = png(200, 200, BufferedImage.TYPE_INT_RGB);
        byte[] cortada = Arrays.copyOf(entera, 45);

        assertThrows(IllegalArgumentException.class, () -> LecturaImagen.leer(cortada));
    }
}

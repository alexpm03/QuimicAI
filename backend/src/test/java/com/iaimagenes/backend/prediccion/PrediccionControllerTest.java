package com.iaimagenes.backend.prediccion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.iaimagenes.backend.lector.LectorLetras;
import com.iaimagenes.backend.prediccion.Prediccion.Probabilidad;

/** La API sin cargar la red: el clasificador y el lector son simulados. */
@WebMvcTest(PrediccionController.class)
@AutoConfigureMockMvc(addFilters = false)
class PrediccionControllerTest {

    @Autowired
    private MockMvc api;

    @MockitoBean
    private ClasificadorService clasificador;
    @MockitoBean
    private LectorService lector;
    @MockitoBean
    private CatalogoCompuestos catalogo;

    @BeforeEach
    void prepararCatalogo() {
        when(catalogo.buscar("fenol")).thenReturn(new CatalogoCompuestos.Compuesto("fenol", "Fenol", "C6H6O", "fenol"));
        when(catalogo.buscar("tolueno"))
                .thenReturn(new CatalogoCompuestos.Compuesto("tolueno", "Tolueno", "C7H8", "tolueno"));
    }

    private static MockMultipartFile imagen() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", salida);
        return new MockMultipartFile("imagen", "fenol.png", "image/png", salida.toByteArray());
    }

    @Test
    void devuelveLaPrediccionCorregidaYLoQueDeciaLaRed() throws Exception {
        Prediccion red = new Prediccion("tolueno", 0.8,
                List.of(new Probabilidad("tolueno", 0.8), new Probabilidad("fenol", 0.2)));
        Prediccion corregida = new Prediccion("fenol", 0.83,
                List.of(new Probabilidad("fenol", 0.83), new Probabilidad("tolueno", 0.17)));
        when(clasificador.clasificar(any(BufferedImage.class))).thenReturn(red);
        when(lector.corregir(any(), any())).thenReturn(
                new LectorService.Corregida(corregida, new LectorLetras.Resultado(List.of(), 1, 0), false));

        api.perform(multipart("/api/predict").file(imagen()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Fenol"))
                .andExpect(jsonPath("$.formula").value("C6H6O"))
                .andExpect(jsonPath("$.ranking.length()").value(2))
                .andExpect(jsonPath("$.letras.oxigenos").value(1))
                .andExpect(jsonPath("$.letras.redDecia").value("Tolueno"));
    }

    @Test
    void sinLectorNoHayLetras() throws Exception {
        Prediccion red = new Prediccion("fenol", 1, List.of(new Probabilidad("fenol", 1)));
        when(clasificador.clasificar(any(BufferedImage.class))).thenReturn(red);
        when(lector.corregir(any(), any())).thenReturn(new LectorService.Corregida(red, null, false));

        api.perform(multipart("/api/predict").file(imagen()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.letras").isEmpty());
    }

    @Test
    void unArchivoVacioOQueNoEsImagenDa400ConElMotivo() throws Exception {
        api.perform(multipart("/api/predict").file(new MockMultipartFile("imagen", new byte[0])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("No se ha enviado ninguna imagen."));
        api.perform(multipart("/api/predict").file(new MockMultipartFile("imagen", "hola".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void enviaLaListaDeCompuestos() throws Exception {
        when(catalogo.todos()).thenReturn(List.of(new CatalogoCompuestos.Compuesto("fenol", "Fenol", "C6H6O", "fenol")));

        api.perform(get("/api/compuestos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clave").value("fenol"));
    }
}

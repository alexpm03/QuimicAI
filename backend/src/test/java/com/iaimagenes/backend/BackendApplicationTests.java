package com.iaimagenes.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * La aplicación entera con el modelo entrenado de verdad. Si no están las carpetas modelo/ y modelo_lector/
 * (se descargan de Releases), estas pruebas se saltan. Las imágenes son los ejemplos del portal: comprueban
 * que todo encaja, no lo bien que acierta la red (eso lo mide EvaluarPruebas con imágenes reales).
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("hayModelo")
class BackendApplicationTests {

    private static final Path EJEMPLOS = Path.of("../frontend/public/ejemplos");

    @Autowired
    private MockMvc api;

    static boolean hayModelo() {
        return Files.exists(Path.of("../modelo/synset.txt")) && Files.exists(Path.of("../modelo_lector/synset.txt"));
    }

    private String analizar(String ejemplo) throws Exception {
        byte[] png = Files.readAllBytes(EJEMPLOS.resolve(ejemplo + ".png"));
        return api.perform(multipart("/api/predict").file(new MockMultipartFile("imagen", png)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cafeina", "aspirina", "paracetamol", "dopamina"})
    void reconoceLosEjemplos(String ejemplo) throws Exception {
        byte[] png = Files.readAllBytes(EJEMPLOS.resolve(ejemplo + ".png"));
        api.perform(multipart("/api/predict").file(new MockMultipartFile("imagen", png)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compuesto").value(ejemplo))
                .andExpect(jsonPath("$.letras.desconocida").value(false));
    }

    @Test
    void avisaDeUnaMoleculaFueraDeLaLista() throws Exception {
        byte[] png = Files.readAllBytes(EJEMPLOS.resolve("histamina.png"));
        api.perform(multipart("/api/predict").file(new MockMultipartFile("imagen", png)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.letras.nitrogenos").value(3))
                .andExpect(jsonPath("$.letras.desconocida").value(true));
    }

    @Test
    void variasPeticionesALaVezDanLoMismoQueUnaSola() throws Exception {
        String sola = analizar("cafeina");
        try (ExecutorService hilos = Executors.newFixedThreadPool(8)) {
            List<Future<String>> respuestas = IntStream.range(0, 24)
                    .mapToObj(i -> hilos.submit(() -> analizar("cafeina")))
                    .toList();
            for (Future<String> respuesta : respuestas) {
                assertEquals(sola, respuesta.get());
            }
        }
    }

    @Test
    void elLaboratorioDescribeLaRedCargada() throws Exception {
        api.perform(get("/api/laboratorio/arquitectura"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clases").value(30))
                .andExpect(jsonPath("$.capas").isNotEmpty());
    }
}

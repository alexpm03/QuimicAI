package com.iaimagenes.backend.practica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.iaimagenes.backend.cuenta.UsuarioRepository;
import com.iaimagenes.backend.laboratorio.InspectorRed;
import com.iaimagenes.backend.prediccion.ClasificadorService;
import com.iaimagenes.backend.prediccion.LectorService;

/**
 * El recorrido de un estudiante contra la base de datos de verdad (H2, o PostgreSQL en GitHub Actions):
 * se registra, entra, falla, acierta y ve su progreso. La red neuronal no hace falta aquí y se simula.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PracticaIntegracionTest {

    private static final Instant HOY = Instant.parse("2027-01-10T10:00:00Z");

    @Autowired
    private MockMvc api;
    @Autowired
    private UsuarioRepository usuarios;
    @Autowired
    private PracticaService practica;

    @MockitoBean
    private Clock reloj;
    @MockitoBean
    private ClasificadorService clasificador;
    @MockitoBean
    private LectorService lector;
    @MockitoBean
    private InspectorRed inspector;

    @BeforeEach
    void empezarDeCero() {
        when(reloj.instant()).thenReturn(HOY);
        usuarios.deleteAll();
    }

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post(ruta).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private void registrar(String email, int estado) throws Exception {
        api.perform(json("/api/cuenta/registro", """
                {"email": "%s", "nombre": "Ana", "clave": "carbono-14"}""".formatted(email)))
                .andExpect(status().is(estado));
    }

    private MockHttpSession entrar(String email, String clave, int estado) throws Exception {
        return (MockHttpSession) api.perform(post("/api/cuenta/entrar").with(csrf())
                .param("email", email).param("clave", clave))
                .andExpect(status().is(estado))
                .andReturn().getRequest().getSession();
    }

    private void responder(MockHttpSession sesion, String clave, String smiles, boolean correcta) throws Exception {
        api.perform(json("/api/practica/" + clave + "/respuesta", "{\"smiles\": \"" + smiles + "\"}").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correcta").value(correcta));
    }

    @Test
    void sinCuentaSePuedePracticarPeroNoVerElProgreso() throws Exception {
        api.perform(get("/api/practica/siguiente").param("tema", "Éteres"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tema").value("Éteres"))
                .andExpect(jsonPath("$.smiles").doesNotExist());
        api.perform(json("/api/practica/propano/respuesta", "{\"smiles\": \"CCC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correcta").value(true));
        api.perform(get("/api/practica/progreso")).andExpect(status().isUnauthorized());
        api.perform(get("/api/cuenta")).andExpect(jsonPath("$.nombre").isEmpty());
    }

    @Test
    void elProgresoSeGuardaEnLaCuenta() throws Exception {
        registrar("Ana@Ejemplo.test", 201);
        MockHttpSession sesion = entrar("ana@ejemplo.test", "carbono-14", 204);

        responder(sesion, "propano", "CC", false);
        responder(sesion, "pentano", "CCCCC", true);

        api.perform(get("/api/cuenta").session(sesion)).andExpect(jsonPath("$.nombre").value("Ana"));
        api.perform(get("/api/practica/progreso").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuestas").value(2))
                .andExpect(jsonPath("$.aciertos").value(1))
                .andExpect(jsonPath("$.temas[0].tema").value("Alcanos"))
                .andExpect(jsonPath("$.temas[0].practicados").value(2))
                .andExpect(jsonPath("$.temas[0].pendientes").value(0));
    }

    @Test
    void loFalladoVuelveASalirAntesQueLoNuevo() throws Exception {
        registrar("ana@ejemplo.test", 201);
        Long ana = usuarios.findByEmail("ana@ejemplo.test").orElseThrow().id();
        practica.rendirse(ana, new CatalogoEjercicios("../datos/ejercicios.csv").buscar("trimetilpentano").orElseThrow());

        assertNotEquals("trimetilpentano", practica.siguiente(ana, "Alcanos", null).clave());

        when(reloj.instant()).thenReturn(HOY.plus(Duration.ofMinutes(10)));
        assertEquals("trimetilpentano", practica.siguiente(ana, "Alcanos", null).clave());
        assertNotEquals("trimetilpentano", practica.siguiente(ana, "Alcanos", "trimetilpentano").clave());
    }

    @Test
    void unDibujoAMediasNoCuentaComoFallo() throws Exception {
        registrar("ana@ejemplo.test", 201);
        MockHttpSession sesion = entrar("ana@ejemplo.test", "carbono-14", 204);

        responder(sesion, "propano", "", false);

        api.perform(get("/api/practica/progreso").session(sesion)).andExpect(jsonPath("$.respuestas").value(0));
    }

    @Test
    void rechazaCuentasRepetidasYContrasenasIncorrectas() throws Exception {
        registrar("ana@ejemplo.test", 201);
        registrar("ANA@ejemplo.test", 409);
        registrar("esto no es un email", 400);
        entrar("ana@ejemplo.test", "otra-clave", 401);
        entrar("nadie@ejemplo.test", "carbono-14", 401);
    }

    @Test
    void sinTokenCsrfNoSePuedeEscribir() throws Exception {
        api.perform(post("/api/practica/propano/solucion")).andExpect(status().isForbidden());
    }

    @Test
    void alSalirSeCierraLaSesion() throws Exception {
        registrar("ana@ejemplo.test", 201);
        MockHttpSession sesion = entrar("ana@ejemplo.test", "carbono-14", 204);

        api.perform(post("/api/cuenta/salir").with(csrf()).session(sesion)).andExpect(status().isNoContent());

        assertTrue(sesion.isInvalid());
    }

    @Test
    void validaLoQueLlega() throws Exception {
        api.perform(json("/api/practica/no_existe/respuesta", "{\"smiles\": \"C\"}")).andExpect(status().isNotFound());
        api.perform(json("/api/practica/propano/respuesta", "{\"smiles\": \"" + "C".repeat(301) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Ese dibujo es demasiado grande."));
        api.perform(get("/api/practica/siguiente").param("tema", "Magia")).andExpect(status().isBadRequest());
        api.perform(json("/api/practica/propano/solucion", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.svg").isNotEmpty());
    }
}

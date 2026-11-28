package mx.edu.backendacademico.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@Testcontainers
class IdempotenciaAlumnoIntegrationTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void solicitudesConcurrentesConLaMismaClaveCreanUnSoloAlumno() throws Exception {
        String suffix = suffix();
        String key = "alumno-" + suffix;
        String matricula = "I" + suffix;
        String body = alumnoJson(matricula, "Nombre " + suffix, suffix + "@u.mx");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Callable<MvcResult> request = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("No inició la prueba concurrente");
                }
                return mvc.perform(post("/api/v1/alumnos")
                                .header("Idempotency-Key", key)
                                .contentType("application/json")
                                .content(body))
                        .andReturn();
            };
            Future<MvcResult> first = executor.submit(request);
            Future<MvcResult> second = executor.submit(request);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            MvcResult response1 = first.get(20, TimeUnit.SECONDS);
            MvcResult response2 = second.get(20, TimeUnit.SECONDS);

            assertEquals(201, response1.getResponse().getStatus());
            assertEquals(201, response2.getResponse().getStatus());
            assertEquals(response1.getResponse().getContentAsString(), response2.getResponse().getContentAsString());
            assertEquals(response1.getResponse().getHeader("Location"), response2.getResponse().getHeader("Location"));
            assertNotNull(response1.getResponse().getHeader("Location"));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM alumnos WHERE matricula = ?", Integer.class, matricula));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM idempotencia_alumno WHERE clave = ?", Integer.class, key));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void mismaClaveConContenidoDiferenteDevuelveConflicto() throws Exception {
        String suffix = suffix();
        String key = "alumno-" + suffix;
        String matricula1 = "J" + suffix;
        String matricula2 = "K" + suffix;

        MvcResult first = mvc.perform(post("/api/v1/alumnos")
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content(alumnoJson(matricula1, "Primera " + suffix, suffix + "@u.mx")))
                .andReturn();
        MvcResult second = mvc.perform(post("/api/v1/alumnos")
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content(alumnoJson(matricula2, "Segunda " + suffix, suffix + "@u.mx")))
                .andReturn();

        assertEquals(201, first.getResponse().getStatus());
        assertEquals(409, second.getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM alumnos WHERE matricula IN (?, ?)", Integer.class, matricula1, matricula2));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM idempotencia_alumno WHERE clave = ?", Integer.class, key));
    }

    @Test
    void mismoContenidoConPropiedadesEnOtroOrdenReproduceLaRespuesta() throws Exception {
        String suffix = suffix();
        String key = "alumno-" + suffix;
        String matricula = "L" + suffix;
        String nombre = "Nombre " + suffix;
        String correo = suffix + "@u.mx";

        MvcResult first = mvc.perform(post("/api/v1/alumnos")
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content(alumnoJson(matricula, nombre, correo)))
                .andReturn();
        MvcResult second = mvc.perform(post("/api/v1/alumnos")
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content(String.format(
                                "{\"correo\":\"%s\",\"nombre\":\"%s\",\"matricula\":\"%s\"}",
                                correo, nombre, matricula)))
                .andReturn();

        assertEquals(201, first.getResponse().getStatus());
        assertEquals(201, second.getResponse().getStatus());
        assertEquals(first.getResponse().getContentAsString(), second.getResponse().getContentAsString());
        assertEquals(first.getResponse().getHeader("Location"), second.getResponse().getHeader("Location"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM alumnos WHERE matricula = ?", Integer.class, matricula));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM idempotencia_alumno WHERE clave = ?", Integer.class, key));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private static String alumnoJson(String matricula, String nombre, String correo) {
        return String.format(
                "{\"matricula\":\"%s\",\"nombre\":\"%s\",\"correo\":\"%s\"}",
                matricula, nombre, correo);
    }
}

package ar.edu.utn.frc.club.socios.inasistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Lo que solo se ve con PostgreSQL (documento 05, 4.5): la aplicación entera, por HTTP, con el token de servicio.
 * Incluye el criterio de aceptación del plan: la tercera inasistencia crea la suspensión.
 * No es @Transactional (ni la clase ni los métodos): cada pedido confirma de verdad, como en el compose, y la
 * restricción única choca en la base. Por eso el @AfterEach borra lo que se creó.
 * Con el Clock de @TestBean y el espía tiene su propio contexto y su propio contenedor.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class InasistenciasIntegracionTest {

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = Tokens.SOCIO_PLENO;

    /** El reloj de inasistencia-primera e inasistencia-tercera. */
    private static final Instant AHORA = Instant.parse("2026-11-15T05:00:00Z");

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(AHORA, ZoneOffset.UTC);
    }

    /** El repositorio real, salvo en el test de la restricción, que intercepta una búsqueda. */
    @MockitoSpyBean
    private InasistenciaRepository inasistencias;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private JdbcTemplate jdbc;

    /** Primero las que apuntan a otras: inasistencia → suspensión → socio. */
    @AfterEach
    void borrarLoQueSeCreo() {
        jdbc.update("DELETE FROM inasistencia");
        jdbc.update("DELETE FROM suspension");
        jdbc.update("DELETE FROM socio");
    }

    private void existe(String sub, CategoriaSocio categoria) {
        socios.save(new Socio(sub, "Socio de prueba", categoria, EstadoSocio.ACTIVO, true));
    }

    private ResultActions registrar(String sub, long reservaId, String fecha) throws Exception {
        return mvc.perform(post("/internal/socios/{sub}/inasistencias", sub).with(Tokens.servicio())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"reservaId\": %d, \"fecha\": \"%s\", \"motivo\": \"NO_ASISTIO\" }".formatted(reservaId, fecha)));
    }

    private static void esperarJson(ResultActions resultado, int estado, String esperado) throws Exception {
        String cuerpo = resultado.andExpect(status().is(estado))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals(esperado, cuerpo, true);
    }

    private static Instant instante(Object columna) {
        return ((Timestamp) columna).toInstant();
    }

    private long filas(String consulta, Object... parametros) {
        return jdbc.queryForObject(consulta, Long.class, parametros);
    }

    /** Criterio de aceptación del plan (tabla de A en la sección 3), con las fechas de inasistencia-tercera. */
    @Test
    void laTerceraInasistenciaCreaLaSuspension() throws Exception {
        existe(PLENO, CategoriaSocio.PLENO);

        esperarJson(registrar(PLENO, 40, "2026-10-01T02:00:00Z"), 201, """
                { "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
                """);
        esperarJson(registrar(PLENO, 41, "2026-10-20T02:00:00Z"), 201, """
                { "inasistenciasEnVentana": 2, "suspendido": false, "suspendidoHasta": null }
                """);
        esperarJson(registrar(PLENO, 42, "2026-11-15T02:00:00Z"), 201, """
                { "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
                """);

        // La elegibilidad ya la muestra: ms-observaciones no lo va a dejar reservar (R1)
        mvc.perform(get("/internal/socios/{sub}/elegibilidad", PLENO).with(Tokens.servicio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspendidoHasta").value("2026-12-15T02:00:00Z"));

        // En la base: una suspensión, de la fecha de la tercera a 30 días después, que consumió las tres
        List<Map<String, Object>> suspensiones = jdbc.queryForList("SELECT id, desde, hasta FROM suspension");
        assertThat(suspensiones).hasSize(1);
        Map<String, Object> suspension = suspensiones.get(0);
        assertThat(instante(suspension.get("desde"))).isEqualTo(Instant.parse("2026-11-15T02:00:00Z"));
        assertThat(instante(suspension.get("hasta"))).isEqualTo(Instant.parse("2026-12-15T02:00:00Z"));
        assertThat(jdbc.queryForList("SELECT suspension_id FROM inasistencia ORDER BY reserva_id", Long.class))
                .containsExactly((Long) suspension.get("id"), (Long) suspension.get("id"), (Long) suspension.get("id"));
    }

    @Test
    void repetirLaReservaDejaUnaSolaFila() throws Exception {
        existe(PLENO, CategoriaSocio.PLENO);

        registrar(PLENO, 42, "2026-11-15T02:00:00Z").andExpect(status().isCreated());
        esperarJson(registrar(PLENO, 42, "2026-11-15T02:00:00Z"), 200, """
                { "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
                """);

        assertThat(filas("SELECT count(*) FROM inasistencia WHERE reserva_id = 42")).isEqualTo(1);
    }

    /**
     * El caso que el bloqueo no ve (documento 05, 4.3): la misma reservaId con otro sub. El espía hace que la primera
     * búsqueda no vea la fila de socio.pleno, así el guardado choca de verdad con uk_inasistencia_reserva. La segunda
     * búsqueda, en otra transacción, la encuentra y responde como una repetición. Si registrar fuera @Transactional,
     * esa búsqueda caería en la transacción rota y fallaría.
     */
    @Test
    void laRestriccionUnicaRespondeComoRepeticion() throws Exception {
        existe(PLENO, CategoriaSocio.PLENO);
        existe(INICIAL, CategoriaSocio.INICIAL);
        registrar(PLENO, 42, "2026-11-15T02:00:00Z").andExpect(status().isCreated());
        // Un repositorio de Spring Data es un proxy de una interfaz: no hay "método real" para doCallRealMethod().
        // El espía delega en el repositorio verdadero, y esa delegación es su respuesta por defecto.
        Answer<?> delRepositorioReal = Mockito.mockingDetails(inasistencias).getMockCreationSettings().getDefaultAnswer();
        doReturn(Optional.empty()).doAnswer(delRepositorioReal).when(inasistencias).findByReservaId(42L);

        esperarJson(registrar(INICIAL, 42, "2026-11-15T02:00:00Z"), 200, """
                { "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
                """);

        assertThat(filas("SELECT count(*) FROM inasistencia WHERE reserva_id = 42")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT socio_id FROM inasistencia WHERE reserva_id = 42", String.class))
                .isEqualTo(PLENO);
        assertThat(filas("SELECT count(*) FROM inasistencia WHERE socio_id = ?", INICIAL)).isZero();
        assertThat(filas("SELECT count(*) FROM suspension WHERE socio_id = ?", INICIAL)).isZero();
    }
}

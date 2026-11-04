package ar.edu.utn.frc.club.socios.suspension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Levantar una suspensión, por HTTP y contra PostgreSQL (decisión 0023, punto 6; 0012, puntos 4 y 5): COMISION hace el
 * DELETE y la elegibilidad que usa ms-observaciones (A.3) deja de mostrarla, en el mismo instante. Con un Clock fijo
 * (los tests no dependen de la hora real), así que tiene su propio contexto y su propio contenedor, como
 * InasistenciasIntegracionTest. No es @Transactional: cada pedido confirma de verdad, y el @AfterEach borra las filas
 * de este socio, primero las que apuntan a otras.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class LevantarSuspensionIntegracionTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;

    /** El reloj de inasistencia-tercera: la suspensión de R4 va de 2026-11-15T02:00Z a 2026-12-15T02:00Z. */
    private static final Instant AHORA = Instant.parse("2026-11-15T05:00:00Z");
    private static final String FIN_R4 = "2026-12-15T02:00:00Z";

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(AHORA, ZoneOffset.UTC);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void crearSocio() {
        socios.save(new Socio(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true));
    }

    @AfterEach
    void borrarLasFilasDeEsteSocio() {
        jdbc.update("DELETE FROM inasistencia WHERE socio_id = ?", PLENO);
        jdbc.update("DELETE FROM suspension WHERE socio_id = ?", PLENO);
        jdbc.update("DELETE FROM socio WHERE id = ?", PLENO);
    }

    // Ayudas

    /** POST de COMISION; devuelve el id de la suspensión creada. */
    private long suspensionManual(String desde, String hasta) throws Exception {
        String respuesta = mvc.perform(post("/api/socios/{id}/suspensiones", PLENO).with(Tokens.comision())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"desde\": \"%s\", \"hasta\": \"%s\" }".formatted(desde, hasta)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta).path("id").asLong();
    }

    private void levantar(long sid) throws Exception {
        mvc.perform(delete("/api/socios/{id}/suspensiones/{sid}", PLENO, sid).with(Tokens.comision()))
                .andExpect(status().isNoContent());
    }

    private ResultActions elegibilidad() throws Exception {
        return mvc.perform(get("/internal/socios/{sub}/elegibilidad", PLENO).with(Tokens.servicio()))
                .andExpect(status().isOk());
    }

    private ResultActions inasistencia(long reservaId, String fecha) throws Exception {
        return mvc.perform(post("/internal/socios/{sub}/inasistencias", PLENO).with(Tokens.servicio())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"reservaId\": %d, \"fecha\": \"%s\", \"motivo\": \"NO_ASISTIO\" }".formatted(reservaId,
                        fecha)));
    }

    /** Las tres inasistencias de inasistencia-tercera: la tercera crea la suspensión de R4. Devuelve su id. */
    private long suspensionDeR4() throws Exception {
        inasistencia(40, "2026-10-01T02:00:00Z").andExpect(status().isCreated());
        inasistencia(41, "2026-10-20T02:00:00Z").andExpect(status().isCreated());
        inasistencia(42, "2026-11-15T02:00:00Z").andExpect(status().isCreated())
                .andExpect(jsonPath("$.suspendidoHasta").value(FIN_R4));
        return jdbc.queryForObject("SELECT id FROM suspension WHERE socio_id = ?", Long.class, PLENO);
    }

    // Tests

    /**
     * El test que pidió A: después de levantarla, la elegibilidad devuelve suspendidoHasta null. Es el valor límite: se
     * levanta en AHORA y se consulta en AHORA, el mismo instante.
     */
    @Test
    void despuesDeLevantarlaLaElegibilidadDevuelveSuspendidoHastaNull() throws Exception {
        long sid = suspensionManual("2026-11-10T00:00:00Z", "2026-12-10T00:00:00Z");
        elegibilidad().andExpect(jsonPath("$.suspendidoHasta").value("2026-12-10T00:00:00Z"));

        levantar(sid);

        elegibilidad().andExpect(jsonPath("$.suspendidoHasta").value(Matchers.nullValue()));
        mvc.perform(get("/api/socios/{id}/suspensiones", PLENO).with(Tokens.comision()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].levantadaEn").value(AHORA.toString()))
                .andExpect(jsonPath("$[0].vigente").value(false))
                .andExpect(jsonPath("$[0].hasta").value("2026-12-10T00:00:00Z"));
        assertThat(jdbc.queryForObject("SELECT levantada_en FROM suspension WHERE id = ?", Timestamp.class, sid)
                .toInstant()).isEqualTo(AHORA);
    }

    /**
     * Dos vigentes a la vez: VigenciaSuspensiones muestra el hasta más lejano (0012, punto 5). Se levanta justo esa,
     * la manual, para que el test diga algo: si se levantara la otra, la respuesta no cambiaría. Queda el hasta de la
     * de R4, no null.
     */
    @Test
    void conDosVigentesAlLevantarUnaLaElegibilidadMuestraElHastaDeLaOtra() throws Exception {
        suspensionDeR4();
        long manual = suspensionManual("2026-11-15T04:00:00Z", "2027-01-15T00:00:00Z");
        elegibilidad().andExpect(jsonPath("$.suspendidoHasta").value("2027-01-15T00:00:00Z"));

        levantar(manual);

        elegibilidad().andExpect(jsonPath("$.suspendidoHasta").value(FIN_R4));
    }

    /**
     * Levantar la de R4 perdona la sanción, no las faltas (0023, punto 6): sus tres inasistencias siguen consumidas, y
     * una cuarta cuenta 1 y no vuelve a suspender (0012, punto 4).
     */
    @Test
    void levantarLaDeR4NoLiberaSusInasistencias() throws Exception {
        long r4 = suspensionDeR4();

        levantar(r4);

        elegibilidad().andExpect(jsonPath("$.suspendidoHasta").value(Matchers.nullValue()));
        assertThat(jdbc.queryForList("SELECT suspension_id FROM inasistencia WHERE socio_id = ? ORDER BY reserva_id",
                Long.class, PLENO)).containsExactly(r4, r4, r4);
        inasistencia(43, "2026-11-15T04:00:00Z").andExpect(status().isCreated())
                .andExpect(jsonPath("$.inasistenciasEnVentana").value(1))
                .andExpect(jsonPath("$.suspendido").value(false))
                .andExpect(jsonPath("$.suspendidoHasta").value(Matchers.nullValue()));
    }

    /** Un segundo DELETE responde 204 igual y no mueve el instante (0023, punto 6). */
    @Test
    void levantarDosVecesResponde204YConservaElPrimerInstante() throws Exception {
        long sid = suspensionManual("2026-11-10T00:00:00Z", "2026-12-10T00:00:00Z");

        levantar(sid);
        levantar(sid);

        assertThat(jdbc.queryForObject("SELECT levantada_en FROM suspension WHERE id = ?", Timestamp.class, sid)
                .toInstant()).isEqualTo(AHORA);
    }

    /** ddl-auto: update crea la columna y acepta null: las suspensiones que ya existían no cambian. */
    @Test
    void laColumnaLevantadaEnExisteYAceptaNull() {
        List<String> aceptaNull = jdbc.queryForList("""
                SELECT is_nullable FROM information_schema.columns
                WHERE table_schema = 'socios' AND table_name = 'suspension' AND column_name = 'levantada_en'
                """, String.class);

        assertThat(aceptaNull).containsExactly("YES");
    }
}

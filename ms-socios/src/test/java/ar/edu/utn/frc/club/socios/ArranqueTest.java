package ar.edu.utn.frc.club.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.socios.inasistencia.InasistenciasProperties;
import ar.edu.utn.frc.club.socios.socio.CupoProperties;
import ar.edu.utn.frc.club.socios.suspension.SuspensionProperties;

/** La aplicación completa arranca contra PostgreSQL, como en el compose. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock clock;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CupoProperties cupos;

    @Autowired
    private InasistenciasProperties inasistencias;

    @Autowired
    private SuspensionProperties suspension;

    /** El servicio se conecta a la base y trabaja en su esquema, no en public. */
    @Test
    void arrancaYSeConectaAlEsquemaSocios() {
        assertThat(jdbc.queryForObject("SELECT current_schema()", String.class)).isEqualTo("socios");
    }

    /** Hibernate (ddl-auto: update) crea las tablas de las entidades en el esquema socios, y ninguna en public. */
    @Test
    void hibernateCreaLasTablasEnElEsquemaSocios() {
        String consulta = "SELECT table_name FROM information_schema.tables WHERE table_schema = ?";

        assertThat(jdbc.queryForList(consulta, String.class, "socios"))
                .contains("socio", "habilitacion", "suspension", "inasistencia");
        assertThat(jdbc.queryForList(consulta, String.class, "public"))
                .doesNotContain("socio", "habilitacion", "suspension", "inasistencia");
    }

    /** Documento 05, 4.3: la base garantiza una sola inasistencia por reserva, aunque lleguen dos pedidos a la vez. */
    @Test
    void laTablaInasistenciaTieneLaRestriccionUnicaEnReservaId() {
        String consulta = """
                SELECT ccu.column_name
                FROM information_schema.table_constraints tc
                JOIN information_schema.constraint_column_usage ccu
                  ON ccu.constraint_name = tc.constraint_name AND ccu.table_schema = tc.table_schema
                WHERE tc.table_schema = 'socios' AND tc.table_name = 'inasistencia'
                  AND tc.constraint_type = 'UNIQUE' AND tc.constraint_name = 'uk_inasistencia_reserva'
                """;

        assertThat(jdbc.queryForList(consulta, String.class)).containsExactly("reserva_id");
    }

    /** src/test/resources/application.properties apaga data.sql: los tests no dependen de los socios de prueba. */
    @Test
    void elDataSqlNoSeCargaEnLosTests() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM socio", Long.class)).isZero();
    }

    /** Anexo A.7: los cupos de R2 se leen del application.yml. */
    @Test
    void losCuposSeLeenDelApplicationYml() {
        assertThat(cupos).isEqualTo(new CupoProperties(1, 2, 4));
    }

    /** Anexo A.7: los parámetros de R4 se leen del application.yml, en días de 24 h. */
    @Test
    void losParametrosDeR4SeLeenDelApplicationYml() {
        assertThat(inasistencias).isEqualTo(new InasistenciasProperties(Duration.ofDays(90), 3));
        assertThat(suspension).isEqualTo(new SuspensionProperties(Duration.ofDays(30)));
    }

    /** Plan 2.1: todo instante en UTC. */
    @Test
    void elRelojEstaEnUtc() {
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
    }

    /** Plan 2.3: el healthcheck del compose lo pide sin token y busca "UP"; con la base conectada. */
    @Test
    void healthEsPublicoYDaUpConLaBase() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    /**
     * Swagger muestra el ping, la elegibilidad y las inasistencias, y no el controller que existe solo en
     * ConversorConectadoTest.
     */
    @Test
    void laDescripcionDeSwaggerEsPublicaYMuestraSoloLosEndpointsReales() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/socios/ping']").exists())
                .andExpect(jsonPath("$.paths['/internal/socios/{sub}/elegibilidad'].get").exists())
                .andExpect(jsonPath("$.paths['/internal/socios/{sub}/inasistencias'].post").exists())
                .andExpect(jsonPath("$.paths['/prueba/solo-socio']").doesNotExist());
    }

    /** Se pide index.html porque /swagger-ui.html solo redirige ahí. */
    @Test
    void laInterfazDeSwaggerEsPublica() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    /** SwaggerConfig declara el token: sin esto, la interfaz no muestra "Authorize". */
    @Test
    void laDescripcionDeclaraElTokenJwt() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.securitySchemes['bearer-jwt'].type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes['bearer-jwt'].scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0]['bearer-jwt']").exists());
    }

    /** En la aplicación real, no solo en el @WebMvcTest: el 401 sale con el ProblemDetail de commons. */
    @Test
    void pingSinTokenEs401ConProblemDetail() throws Exception {
        mvc.perform(get("/api/socios/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }
}

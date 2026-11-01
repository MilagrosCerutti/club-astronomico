package ar.edu.utn.frc.club.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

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

    /** El servicio se conecta a la base y trabaja en su esquema, no en public. */
    @Test
    void arrancaYSeConectaAlEsquemaSocios() {
        assertThat(jdbc.queryForObject("SELECT current_schema()", String.class)).isEqualTo("socios");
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

    /** En la aplicación real, no solo en el @WebMvcTest: el 401 sale con el ProblemDetail de commons. */
    @Test
    void pingSinTokenEs401ConProblemDetail() throws Exception {
        mvc.perform(get("/api/socios/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }
}

package ar.edu.utn.frc.club.socios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** La aplicación completa arranca contra PostgreSQL, como en el compose. */
@SpringBootTest
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock clock;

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
}

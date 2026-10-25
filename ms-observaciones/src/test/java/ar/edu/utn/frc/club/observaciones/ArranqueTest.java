package ar.edu.utn.frc.club.observaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/** La aplicación completa arranca contra PostgreSQL, como en el compose, con los cuatro archivos importados. */
@SpringBootTest
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private Environment entorno;

    @Autowired
    private Clock reloj;

    /** Plan 2.6: reservas.yml llega por spring.config.import (los otros tres, vacíos, no rompen el arranque). */
    @Test
    void losParametrosDeReservasLleganPorElImport() {
        assertThat(entorno.getProperty("reservas.anticipacion.min-horas")).isEqualTo("2");
        assertThat(entorno.getProperty("demo.desfase-reloj")).isEqualTo("PT0S");
    }

    /** Anexo A.7: fuera del perfil demo, la reevaluación corre una vez por hora. */
    @Test
    void sinPerfilDemoLaReevaluacionEsCadaHora() {
        assertThat(entorno.getProperty("reevaluacion.cron")).isEqualTo("0 0 * * * *");
    }

    /** @ConfigurationPropertiesScan registra DemoProperties y reservas.yml trae PT0S: reloj del sistema en UTC. */
    @Test
    void elRelojDeLaAplicacionEsUtcSinDesfase() {
        assertThat(reloj).isEqualTo(Clock.systemUTC());
    }
}

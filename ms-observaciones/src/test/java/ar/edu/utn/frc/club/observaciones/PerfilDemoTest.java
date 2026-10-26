package ar.edu.utn.frc.club.observaciones;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/** Plan 8.5: con el perfil demo, el documento demo de reservas.yml pisa el cron. */
@SpringBootTest
@ActiveProfiles("demo")
@Import(PostgresDePrueba.class)
class PerfilDemoTest {

    @Autowired
    private Environment entorno;

    @Test
    void conPerfilDemoLaReevaluacionEsCadaMinuto() {
        assertThat(entorno.getProperty("reevaluacion.cron")).isEqualTo("0 * * * * *");
    }

    @Test
    void elPerfilDemoNoCambiaLosDemasParametros() {
        assertThat(entorno.getProperty("reservas.anticipacion.min-horas")).isEqualTo("2");
    }
}

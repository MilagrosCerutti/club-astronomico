package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Lee el noches.yml real, no valores escritos en el test: si cambia una clave o un valor del Anexo A.7, falla. */
class NochesPropertiesTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Configuracion.class);

    @Test
    void leeLosValoresDelAnexoA7() {
        contexto.run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(NochesProperties.class)).isEqualTo(new NochesProperties(48, 8, 24));
        });
    }

    /** Plan 8.5: el perfil demo cambia solo el cupo por equipo. */
    @Test
    void elPerfilDemoCambiaSoloLosVisitantesPorEquipo() {
        contexto.withPropertyValues("spring.profiles.active=demo").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(NochesProperties.class)).isEqualTo(new NochesProperties(48, 2, 24));
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(NochesProperties.class)
    static class Configuracion {
    }
}

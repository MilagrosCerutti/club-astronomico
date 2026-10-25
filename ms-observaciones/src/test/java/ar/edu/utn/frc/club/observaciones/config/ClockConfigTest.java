package ar.edu.utn.frc.club.observaciones.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * Contexto chico, solo con ClockConfig y DemoProperties. Los relojes se comparan con equals
 * (misma base y mismo desfase), así el test no depende de la hora en que se corre.
 */
class ClockConfigTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfig.class, ConPropiedades.class);

    /** En la aplicación las registra @ConfigurationPropertiesScan; acá se registran a mano. */
    @Configuration
    @EnableConfigurationProperties(DemoProperties.class)
    static class ConPropiedades {
    }

    @Test
    void sinLaClaveEsElRelojDelSistemaEnUtc() {
        contexto.run(c -> assertThat(c.getBean(Clock.class)).isEqualTo(Clock.systemUTC()));
    }

    @Test
    void conDesfaseCeroEsElRelojDelSistemaEnUtc() {
        contexto.withPropertyValues("demo.desfase-reloj=PT0S")
                .run(c -> assertThat(c.getBean(Clock.class)).isEqualTo(Clock.systemUTC()));
    }

    @Test
    void conDesfaseDe25HorasAdelantaElReloj() {
        contexto.withPropertyValues("demo.desfase-reloj=PT25H")
                .run(c -> assertThat(c.getBean(Clock.class))
                        .isEqualTo(Clock.offset(Clock.systemUTC(), Duration.ofHours(25))));
    }

    @Test
    void laZonaEsUtcAunqueHayaDesfase() {
        contexto.withPropertyValues("demo.desfase-reloj=PT25H")
                .run(c -> assertThat(c.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC));
    }

    /**
     * Decisión 0005, punto 4: el nombre de la variable que usa C en docker-compose.demo.yml.
     * Reemplaza las variables de entorno de este contexto por un mapa, sin tocar las de la máquina.
     */
    @Test
    void laVariableDeEntornoDemoDesfaseRelojAdelantaElReloj() {
        contexto.withInitializer(c -> c.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                                Map.of("DEMO_DESFASERELOJ", "PT25H"))))
                .run(c -> assertThat(c.getBean(Clock.class))
                        .isEqualTo(Clock.offset(Clock.systemUTC(), Duration.ofHours(25))));
    }
}

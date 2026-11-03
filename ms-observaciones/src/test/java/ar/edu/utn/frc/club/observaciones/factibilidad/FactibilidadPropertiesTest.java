package ar.edu.utn.frc.club.observaciones.factibilidad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class FactibilidadPropertiesTest {
    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(Configuracion.class)
            .withPropertyValues(
                    "factibilidad.elevacion-minima-grados=25",
                    "factibilidad.sol.max-cielo-profundo=-18",
                    "factibilidad.sol.max-brillante=-6",
                    "factibilidad.luna.max-iluminacion=50",
                    "factibilidad.luna.elevacion-horizonte-grados=0",
                    "factibilidad.clima.max-nubosidad=40",
                    "factibilidad.clima.humedad-advertencia=85",
                    "factibilidad.pronostico-alcance-dias=16",
                    "factibilidad.muestreo-minutos=30",
                    "factibilidad.cache.pronostico-minutos=60");

    @Test
    void enlazaLosNombresExactosDelAnexoA7() {
        contexto.run(c -> {
            assertThat(c).hasNotFailed();
            FactibilidadProperties p = c.getBean(FactibilidadProperties.class);
            assertThat(p.sol().maxCieloProfundo()).isEqualTo(-18);
            assertThat(p.sol().maxBrillante()).isEqualTo(-6);
            assertThat(p.luna().maxIluminacion()).isEqualTo(50);
            assertThat(p.clima().maxNubosidad()).isEqualTo(40);
            assertThat(p.clima().humedadAdvertencia()).isEqualTo(85);
            assertThat(p.pronosticoAlcanceDias()).isEqualTo(16);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FactibilidadProperties.class)
    static class Configuracion { }
}

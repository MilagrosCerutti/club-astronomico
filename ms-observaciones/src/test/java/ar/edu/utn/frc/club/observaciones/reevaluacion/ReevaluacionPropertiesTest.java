package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Documento 12, sección 4: sin reevaluacion.cancelacion-clima-horas, ms-observaciones no arranca. Antes valía 0 y R14
 * dejaba de cancelar por clima. Levanta solo el record: ReevaluadorReserva lo necesita en el constructor.
 */
class ReevaluacionPropertiesTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(Configuracion.class);

    /** Sin archivos de configuración, la clave no existe. */
    @Test
    void sinLaClaveFallaAlArrancar() {
        contexto.run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class)
                    .rootCause().hasMessageContaining("'cancelacionClimaHoras'");
        });
    }

    /** Anexo A.7: si cambia la clave o su valor, falla. Sin este caso, un prefijo mal escrito pasaría el test anterior. */
    @Test
    void leeElValorDelReservasYml() {
        contexto.withInitializer(new ConfigDataApplicationContextInitializer()).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(ReevaluacionProperties.class)).isEqualTo(new ReevaluacionProperties(24));
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ReevaluacionProperties.class)
    static class Configuracion {
    }
}

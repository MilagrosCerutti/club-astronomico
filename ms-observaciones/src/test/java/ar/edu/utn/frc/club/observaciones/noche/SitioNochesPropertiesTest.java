package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** 0028-noches-r19-r20.md, punto 12: el sitio de las noches es obligatorio, y se lee del reservas.yml real. */
class SitioNochesPropertiesTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(Configuracion.class);

    /**
     * Sin archivos de configuración, la clave no existe. Levanta solo el record: como el constructor de
     * NochePublicaServiceImpl lo necesita, sin la clave el servicio tampoco arranca.
     */
    @Test
    void sinLaClaveFallaAlArrancar() {
        contexto.run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class);
        });
    }

    /** Anexo A.7: si cambia la clave o su valor, falla. Sin este caso, un prefijo mal escrito pasaría el test anterior. */
    @Test
    void leeElSitioDelReservasYml() {
        contexto.withInitializer(new ConfigDataApplicationContextInitializer()).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(SitioNochesProperties.class)).isEqualTo(new SitioNochesProperties(1L));
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SitioNochesProperties.class)
    static class Configuracion {
    }
}

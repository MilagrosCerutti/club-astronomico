package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Documento 09 de B, 17.6: si falta reservas.cierre-automatico-horas, ms-observaciones no arranca. Levanta solo el record,
 * sin base ni seguridad, como ReservasPropertiesTest de D: CierreSesionService y CierreServiceImpl lo necesitan en el
 * constructor, así que sin la clave el servicio tampoco arranca.
 */
class CierrePropertiesTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(Configuracion.class);

    /** Sin este caso, el de la falla podría fallar por otro motivo (por ejemplo, un prefijo mal escrito). */
    @Test
    void conLaClaveArranca() {
        contexto.withPropertyValues("reservas.cierre-automatico-horas=24").run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(CierreProperties.class)).isEqualTo(new CierreProperties(24));
        });
    }

    /** Antes valía 0 sin avisar: se cerraría a mano solo hasta el fin del turno, y solo apenas termina (0015, punto 10). */
    @Test
    void sinLaClaveFallaAlArrancarYElMensajeNombraLaPropiedad() {
        contexto.run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class)
                    .rootCause().hasMessageContaining("'cierreAutomaticoHoras'");
        });
    }

    /** Anexo A.7: lee el reservas.yml real, por el spring.config.import de application.yml. */
    @Test
    void leeLas24HorasDelReservasYml() {
        contexto.withInitializer(new ConfigDataApplicationContextInitializer()).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(CierreProperties.class).cierreAutomaticoHoras()).isEqualTo(24);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CierreProperties.class)
    static class Configuracion {
    }
}

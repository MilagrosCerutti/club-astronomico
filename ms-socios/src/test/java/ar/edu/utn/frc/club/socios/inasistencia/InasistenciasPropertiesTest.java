package ar.edu.utn.frc.club.socios.inasistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.FieldError;

import ar.edu.utn.frc.club.socios.CausasDeArranque;

/** Anexo A.7: socios.inasistencias.ventana-dias = 90 y .limite = 3 (decisión 0012, punto 1). */
class InasistenciasPropertiesTest {

    /** Solo registra InasistenciasProperties, sin levantar la aplicación ni la base. */
    @Configuration
    @EnableConfigurationProperties(InasistenciasProperties.class)
    static class SoloInasistencias {
    }

    private final ApplicationContextRunner contexto =
            new ApplicationContextRunner().withUserConfiguration(SoloInasistencias.class);

    /** Se comprueba la causa: la validación de socios.inasistencias en ese campo, no otra falla cualquiera. */
    private void noArrancaPorElCampo(String campo, String... propiedades) {
        contexto.withPropertyValues(propiedades).run(c -> {
            assertThat(c).hasFailed();
            BindValidationException causa =
                    CausasDeArranque.buscar(c.getStartupFailure(), BindValidationException.class);
            assertThat(causa.getValidationErrors().getName()).hasToString("socios.inasistencias");
            assertThat(causa.getValidationErrors().getAllErrors())
                    .extracting(error -> ((FieldError) error).getField())
                    .containsExactly(campo);
        });
    }

    /** El 90 del yml son 90 × 24 h exactas, sin días de calendario. */
    @Test
    void conLasDosClavesArrancaYLaVentanaSonNoventaVecesVeinticuatroHoras() {
        contexto.withPropertyValues("socios.inasistencias.ventana-dias=90", "socios.inasistencias.limite=3")
                .run(c -> {
                    InasistenciasProperties parametros = c.getBean(InasistenciasProperties.class);
                    assertThat(parametros.ventanaDias()).isEqualTo(Duration.ofHours(90 * 24));
                    assertThat(parametros.limite()).isEqualTo(3);
                });
    }

    /** Sin @NotNull, la ventana quedaría en null y R4 fallaría recién con la primera inasistencia. */
    @Test
    void siFaltaLaVentanaNoArranca() {
        noArrancaPorElCampo("ventanaDias", "socios.inasistencias.limite=3");
    }

    /** Sin @Positive, el límite quedaría en 0 y cualquier inasistencia suspendería. */
    @Test
    void siFaltaElLimiteNoArranca() {
        noArrancaPorElCampo("limite", "socios.inasistencias.ventana-dias=90");
    }

    /** @DurationMin(days = 1): una ventana de 0 días no contaría ninguna inasistencia anterior. */
    @Test
    void conVentanaCeroNoArranca() {
        noArrancaPorElCampo("ventanaDias", "socios.inasistencias.ventana-dias=0", "socios.inasistencias.limite=3");
    }

    @Test
    void conLimiteCeroNoArranca() {
        noArrancaPorElCampo("limite", "socios.inasistencias.ventana-dias=90", "socios.inasistencias.limite=0");
    }
}

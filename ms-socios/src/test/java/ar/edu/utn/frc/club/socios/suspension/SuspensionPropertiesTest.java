package ar.edu.utn.frc.club.socios.suspension;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.FieldError;

import ar.edu.utn.frc.club.socios.CausasDeArranque;

/** Anexo A.7: socios.suspension.dias = 30 (decisión 0012, punto 3). */
class SuspensionPropertiesTest {

    /** Solo registra SuspensionProperties, sin levantar la aplicación ni la base. */
    @Configuration
    @EnableConfigurationProperties(SuspensionProperties.class)
    static class SoloSuspension {
    }

    private final ApplicationContextRunner contexto =
            new ApplicationContextRunner().withUserConfiguration(SoloSuspension.class);

    /** Se comprueba la causa: la validación de socios.suspension en el campo dias, no otra falla cualquiera. */
    private void noArrancaPorDias(String... propiedades) {
        contexto.withPropertyValues(propiedades).run(c -> {
            assertThat(c).hasFailed();
            BindValidationException causa =
                    CausasDeArranque.buscar(c.getStartupFailure(), BindValidationException.class);
            assertThat(causa.getValidationErrors().getName()).hasToString("socios.suspension");
            assertThat(causa.getValidationErrors().getAllErrors())
                    .extracting(error -> ((FieldError) error).getField())
                    .containsExactly("dias");
        });
    }

    /** El 30 del yml son 30 × 24 h exactas, sin días de calendario. */
    @Test
    void conLaClaveArrancaYLaDuracionSonTreintaVecesVeinticuatroHoras() {
        contexto.withPropertyValues("socios.suspension.dias=30")
                .run(c -> assertThat(c.getBean(SuspensionProperties.class).dias())
                        .isEqualTo(Duration.ofHours(30 * 24)));
    }

    @Test
    void siFaltaLaClaveNoArranca() {
        noArrancaPorDias();
    }

    /** @DurationMin(days = 1): una suspensión de 0 días no se podría crear (desde tiene que ser anterior a hasta). */
    @Test
    void conCeroDiasNoArranca() {
        noArrancaPorDias("socios.suspension.dias=0");
    }
}

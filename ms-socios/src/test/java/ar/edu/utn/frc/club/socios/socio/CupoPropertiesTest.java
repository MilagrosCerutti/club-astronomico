package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.FieldError;

/** Anexo A.7: socios.cupo.inicial / .pleno / .investigador = 1 / 2 / 4. */
class CupoPropertiesTest {

    private final CupoProperties cupos = new CupoProperties(1, 2, 4);

    /** Solo registra CupoProperties, sin levantar la aplicación ni la base. */
    @Configuration
    @EnableConfigurationProperties(CupoProperties.class)
    static class SoloCupos {
    }

    private final ApplicationContextRunner contexto = new ApplicationContextRunner().withUserConfiguration(SoloCupos.class);

    @Test
    void cadaCategoriaTieneSuCupo() {
        assertThat(cupos.cupoDe(CategoriaSocio.INICIAL)).isEqualTo(1);
        assertThat(cupos.cupoDe(CategoriaSocio.PLENO)).isEqualTo(2);
        assertThat(cupos.cupoDe(CategoriaSocio.INVESTIGADOR)).isEqualTo(4);
    }

    @Test
    void conLasTresClavesArranca() {
        contexto.withPropertyValues("socios.cupo.inicial=1", "socios.cupo.pleno=2", "socios.cupo.investigador=4")
                .run(c -> assertThat(c.getBean(CupoProperties.class)).isEqualTo(cupos));
    }

    /**
     * Sin @Positive, el pleno quedaría en 0 y la elegibilidad informaría cupo 0 sin avisar a nadie.
     * Se comprueba la causa: tiene que ser la validación de socios.cupo en el campo pleno, no otra falla cualquiera.
     */
    @Test
    void siFaltaUnaClaveNoArrancaPorLaValidacionDeEsaClave() {
        contexto.withPropertyValues("socios.cupo.inicial=1", "socios.cupo.investigador=4")
                .run(c -> {
                    assertThat(c).hasFailed();
                    BindValidationException causa = buscarCausa(c.getStartupFailure(), BindValidationException.class);
                    assertThat(causa.getValidationErrors().getName()).hasToString("socios.cupo");
                    assertThat(causa.getValidationErrors().getAllErrors())
                            .extracting(error -> ((FieldError) error).getField())
                            .containsExactly("pleno");
                });
    }

    /** Recorre la cadena de causas (getCause) hasta encontrar una del tipo pedido. */
    private static <T extends Throwable> T buscarCausa(Throwable falla, Class<T> tipo) {
        for (Throwable actual = falla; actual != null; actual = actual.getCause()) {
            if (tipo.isInstance(actual)) {
                return tipo.cast(actual);
            }
        }
        throw new AssertionError("La falla no tiene un " + tipo.getSimpleName() + " entre sus causas", falla);
    }
}

package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Documento 12, sección 4: si falta una clave de reservas.*, ms-observaciones no arranca. Levanta solo el record, sin
 * base ni seguridad: como ReservaService y ValidadorTurno lo necesitan en el constructor, sin la clave el servicio
 * tampoco arranca.
 */
class ReservasPropertiesTest {

    /** Las claves del Anexo A.7 que lee ReservasProperties, con sus valores. */
    private static final Map<String, String> TODAS = Map.of(
            "reservas.anticipacion.min-horas", "2",
            "reservas.anticipacion.max-dias", "30",
            "reservas.turno.min-minutos", "30",
            "reservas.turno.max-horas", "6",
            "reservas.turno.multiplo-minutos", "30",
            "reservas.sitio-por-defecto", "1",
            "reservas.cancelacion-tardia-horas", "3");

    private static final ReservasProperties VALORES_A7 = new ReservasProperties(
            new ReservasProperties.Anticipacion(2, 30), new ReservasProperties.Turno(30, 6, 30), 1L, 3);

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(Configuracion.class);

    /** Sin este caso, los de la falla podrían fallar por otro motivo (por ejemplo, un prefijo mal escrito). */
    @Test
    void conTodasLasClavesArranca() {
        contexto.withPropertyValues(comoPares(TODAS, List.of())).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(ReservasProperties.class)).isEqualTo(VALORES_A7);
        });
    }

    /** Una clave por vez, y los dos bloques enteros. El mensaje nombra el campo que falta. */
    @ParameterizedTest(name = "sin {0}")
    @MethodSource("clavesFaltantes")
    void sinUnaClaveFallaAlArrancar(List<String> omitidas, String campo) {
        contexto.withPropertyValues(comoPares(TODAS, omitidas)).run(c -> {
            assertThat(c).hasFailed();
            assertThat(c.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class)
                    .rootCause().hasMessageContaining("'" + campo + "'");
        });
    }

    static Stream<Arguments> clavesFaltantes() {
        return Stream.of(
                Arguments.of(List.of("reservas.anticipacion.min-horas"), "anticipacion.minHoras"),
                Arguments.of(List.of("reservas.anticipacion.max-dias"), "anticipacion.maxDias"),
                Arguments.of(List.of("reservas.turno.min-minutos"), "turno.minMinutos"),
                Arguments.of(List.of("reservas.turno.max-horas"), "turno.maxHoras"),
                Arguments.of(List.of("reservas.turno.multiplo-minutos"), "turno.multiploMinutos"),
                Arguments.of(List.of("reservas.sitio-por-defecto"), "sitioPorDefecto"),
                Arguments.of(List.of("reservas.cancelacion-tardia-horas"), "cancelacionTardiaHoras"),
                Arguments.of(List.of("reservas.anticipacion.min-horas", "reservas.anticipacion.max-dias"), "anticipacion"),
                Arguments.of(List.of("reservas.turno.min-minutos", "reservas.turno.max-horas",
                        "reservas.turno.multiplo-minutos"), "turno"));
    }

    /** Anexo A.7: lee el reservas.yml real, por el spring.config.import de application.yml. */
    @Test
    void leeLosValoresDelReservasYml() {
        contexto.withInitializer(new ConfigDataApplicationContextInitializer()).run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBean(ReservasProperties.class)).isEqualTo(VALORES_A7);
        });
    }

    private static String[] comoPares(Map<String, String> claves, List<String> omitidas) {
        return claves.entrySet().stream()
                .filter(clave -> !omitidas.contains(clave.getKey()))
                .map(clave -> clave.getKey() + "=" + clave.getValue())
                .toArray(String[]::new);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ReservasProperties.class)
    static class Configuracion {
    }
}

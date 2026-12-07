package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * R13 con los valores límite del dominio §5 y los parámetros iniciales del Anexo A.7. Reloj fijo (reglas del equipo,
 * regla 8). ArranqueTest prueba que esos parámetros llegan desde reservas.yml.
 */
class ValidadorTurnoTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final Duration ANTICIPACION_VALIDA = Duration.ofDays(1);
    private static final Duration DURACION_VALIDA = Duration.ofHours(1);
    private static final String R13_ANTICIPACION = "R13_ANTICIPACION";
    private static final String R13_DURACION = "R13_DURACION";

    private final ValidadorTurno validador = new ValidadorTurno(Clock.fixed(AHORA, ZoneOffset.UTC),
            new ReservasProperties(new ReservasProperties.Anticipacion(2, 30),
                    new ReservasProperties.Turno(30, 6, 30), 1L, 3));

    private static FranjaHoraria turno(Duration anticipacion, Duration duracion) {
        Instant inicio = AHORA.plus(anticipacion);
        return new FranjaHoraria(inicio, inicio.plus(duracion));
    }

    private void acepta(FranjaHoraria franja) {
        assertThatCode(() -> validador.validar(franja)).doesNotThrowAnyException();
    }

    private void rechaza(FranjaHoraria franja, String codigo) {
        assertThatThrownBy(() -> validador.validar(franja))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R13");
                    assertThat(e.getCodigo()).isEqualTo(codigo);
                });
    }

    // --- Anticipación ---------------------------------------------------------------------------

    /** Dominio §5: un turno que empieza en 1 h 59 min se rechaza. */
    @ParameterizedTest
    @ValueSource(strings = { "PT1H59M", "PT1H59M59S" })
    void conMenosDeDosHorasSeRechaza(Duration anticipacion) {
        rechaza(turno(anticipacion, DURACION_VALIDA), R13_ANTICIPACION);
    }

    /** Dominio §5: en 2 h pasa. */
    @Test
    void aDosHorasExactasPasa() {
        acepta(turno(Duration.ofHours(2), DURACION_VALIDA));
    }

    @Test
    void aTreintaDiasExactosPasa() {
        acepta(turno(Duration.ofDays(30), DURACION_VALIDA));
    }

    @Test
    void conMasDeTreintaDiasSeRechaza() {
        rechaza(turno(Duration.ofDays(30).plusMinutes(1), DURACION_VALIDA), R13_ANTICIPACION);
    }

    @Test
    void unInicioEnElPasadoSeRechaza() {
        rechaza(turno(Duration.ofHours(-1), DURACION_VALIDA), R13_ANTICIPACION);
    }

    // --- Duración -------------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "PT30M", "PT90M", "PT6H" })
    void unaDuracionPermitidaPasa(Duration duracion) {
        acepta(turno(ANTICIPACION_VALIDA, duracion));
    }

    /** Muy corta (29 min) o que no es múltiplo de 30 min (45 min; 30 min y un segundo). */
    @ParameterizedTest
    @ValueSource(strings = { "PT29M", "PT45M", "PT30M1S" })
    void unaDuracionMuyCortaONoMultiploSeRechaza(Duration duracion) {
        rechaza(turno(ANTICIPACION_VALIDA, duracion), R13_DURACION);
    }

    /** Es múltiplo de 30 min, pero pasa del máximo. */
    @Test
    void conMasDeSeisHorasSeRechaza() {
        rechaza(turno(ANTICIPACION_VALIDA, Duration.ofMinutes(390)), R13_DURACION);
    }

    /** toNanos() desborda con esta duración: el máximo se controla antes, así que no termina en un 500. */
    @Test
    void unaDuracionEnormeSeRechazaSinDesbordar() {
        FranjaHoraria franja = new FranjaHoraria(AHORA.plus(ANTICIPACION_VALIDA), Instant.parse("9000-01-01T00:00:00Z"));

        rechaza(franja, R13_DURACION);
    }

    // --- Orden ----------------------------------------------------------------------------------

    @Test
    void siFallanLasDosElErrorEsElDeLaAnticipacion() {
        rechaza(turno(Duration.ofHours(1), Duration.ofMinutes(45)), R13_ANTICIPACION);
    }

    // --- Cancelar (decisión 0014, puntos 7 y 8) ---------------------------------------------------

    /** Dominio, R15: se cancela "antes de que empiece". En el inicio exacto ya no. */
    @ParameterizedTest
    @ValueSource(strings = { "PT0S", "PT-1S", "PT-30M" })
    void desdeElInicioNoSePuedeCancelar(Duration anticipacion) {
        assertThatThrownBy(() -> validador.validarPlazoParaCancelar(AHORA.plus(anticipacion)))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R15");
                    assertThat(e.getCodigo()).isEqualTo("R15_FUERA_DE_PLAZO");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = { "PT1S", "PT1H59M", "P2D" })
    void antesDelInicioSePuedeCancelar(Duration anticipacion) {
        assertThatCode(() -> validador.validarPlazoParaCancelar(AHORA.plus(anticipacion))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = { "PT1S", "PT2H59M", "PT2H59M59S" })
    void conMenosDeTresHorasEsTardia(Duration anticipacion) {
        assertThat(validador.esCancelacionTardia(AHORA.plus(anticipacion))).isTrue();
    }

    /** R15: "menos de 3 h". A 3 h exactas no es tardía. */
    @ParameterizedTest
    @ValueSource(strings = { "PT3H", "PT3H1S", "P2D" })
    void conTresHorasOMasNoEsTardia(Duration anticipacion) {
        assertThat(validador.esCancelacionTardia(AHORA.plus(anticipacion))).isFalse();
    }

    // --- Inicio actual al modificar (Anexo C.1) -------------------------------------------------

    /** Decisión 0013, punto 6: a menos de 2 h, haya empezado o no, el código es de R15. */
    @ParameterizedTest
    @ValueSource(strings = { "PT1H59M", "PT0S", "PT-30M" })
    void aMenosDeDosHorasDelInicioActualNoSePuedeModificar(Duration anticipacion) {
        assertThatThrownBy(() -> validador.validarPlazoParaModificar(AHORA.plus(anticipacion)))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R15");
                    assertThat(e.getCodigo()).isEqualTo("R15_FUERA_DE_PLAZO");
                });
    }

    /** Dominio, R13: "a 2 h o más". */
    @Test
    void aDosHorasExactasDelInicioActualSePuedeModificar() {
        assertThatCode(() -> validador.validarPlazoParaModificar(AHORA.plus(Duration.ofHours(2))))
                .doesNotThrowAnyException();
    }
}

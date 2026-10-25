package ar.edu.utn.frc.club.commons.tiempo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FranjaHorariaTest {

    private static Instant a(String hora) {
        return Instant.parse("2026-11-15T" + hora + ":00Z");
    }

    private static FranjaHoraria franja(String inicio, String fin) {
        return new FranjaHoraria(a(inicio), a(fin));
    }

    @Nested
    class Validacion {

        @Test
        void sinInicioEsInvalida() {
            assertThatThrownBy(() -> new FranjaHoraria(null, a("21:00")))
                    .isInstanceOf(FranjaHorariaInvalidaException.class);
        }

        @Test
        void sinFinEsInvalida() {
            assertThatThrownBy(() -> new FranjaHoraria(a("20:00"), null))
                    .isInstanceOf(FranjaHorariaInvalidaException.class);
        }

        @Test
        void inicioIgualAlFinEsInvalida() {
            assertThatThrownBy(() -> franja("20:00", "20:00"))
                    .isInstanceOf(FranjaHorariaInvalidaException.class)
                    .hasMessageContaining("anterior al fin");
        }

        @Test
        void finAntesDelInicioEsInvalida() {
            assertThatThrownBy(() -> franja("21:00", "20:00"))
                    .isInstanceOf(FranjaHorariaInvalidaException.class);
        }

        @Test
        void unMinutoDeDuracionEsValida() {
            assertThat(franja("20:00", "20:01").duracion()).isEqualTo(Duration.ofMinutes(1));
        }

        @Test
        void esUnaIllegalArgumentException() {
            assertThat(new FranjaHorariaInvalidaException("x")).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class SeSuperpone {

        @Test
        void contiguasNoSeSuperponenEnNingunSentido() {
            FranjaHoraria primera = franja("20:00", "21:00");
            FranjaHoraria segunda = franja("21:00", "22:00");

            assertThat(primera.seSuperpone(segunda)).isFalse();
            assertThat(segunda.seSuperpone(primera)).isFalse();
        }

        @Test
        void igualesSeSuperponen() {
            assertThat(franja("20:00", "22:00").seSuperpone(franja("20:00", "22:00"))).isTrue();
        }

        @Test
        void unaDentroDeOtraSeSuperponenEnLosDosSentidos() {
            FranjaHoraria grande = franja("20:00", "23:00");
            FranjaHoraria chica = franja("21:00", "21:30");

            assertThat(grande.seSuperpone(chica)).isTrue();
            assertThat(chica.seSuperpone(grande)).isTrue();
        }

        @Test
        void mismoInicioDistintoFinSeSuperponen() {
            assertThat(franja("20:00", "21:00").seSuperpone(franja("20:00", "20:30"))).isTrue();
        }

        @Test
        void unMinutoEnComunSeSuperponen() {
            assertThat(franja("20:00", "21:00").seSuperpone(franja("20:59", "22:00"))).isTrue();
        }

        @Test
        void separadasNoSeSuperponen() {
            assertThat(franja("20:00", "21:00").seSuperpone(franja("21:30", "22:00"))).isFalse();
        }
    }

    @Nested
    class DuracionYContiene {

        @Test
        void duracionDeUnTurnoDe90Minutos() {
            assertThat(franja("20:00", "21:30").duracion()).isEqualTo(Duration.ofMinutes(90));
        }

        @Test
        void contieneElInicio() {
            assertThat(franja("20:00", "21:00").contiene(a("20:00"))).isTrue();
        }

        @Test
        void noContieneElFin() {
            assertThat(franja("20:00", "21:00").contiene(a("21:00"))).isFalse();
        }

        @Test
        void contieneElUltimoInstanteAntesDelFin() {
            assertThat(franja("20:00", "21:00").contiene(a("21:00").minusNanos(1))).isTrue();
        }

        @Test
        void noContieneUnInstanteAnteriorAlInicio() {
            assertThat(franja("20:00", "21:00").contiene(a("20:00").minusNanos(1))).isFalse();
        }
    }

    @Nested
    class Muestras {

        private static final Duration MEDIA_HORA = Duration.ofMinutes(30);

        @Test
        void turnoDe90MinutosDaCuatroMuestrasConExtremos() {
            assertThat(franja("20:00", "21:30").muestras(MEDIA_HORA))
                    .containsExactly(a("20:00"), a("20:30"), a("21:00"), a("21:30"));
        }

        @Test
        void turnoMinimoDe30MinutosDaInicioYFin() {
            assertThat(franja("20:00", "20:30").muestras(MEDIA_HORA))
                    .containsExactly(a("20:00"), a("20:30"));
        }

        @Test
        void duracionNoMultiploDelPasoIncluyeIgualElFin() {
            assertThat(franja("20:00", "21:40").muestras(MEDIA_HORA))
                    .containsExactly(a("20:00"), a("20:30"), a("21:00"), a("21:30"), a("21:40"));
        }

        @Test
        void pasoMayorQueLaDuracionDaInicioYFin() {
            assertThat(franja("20:00", "20:10").muestras(MEDIA_HORA))
                    .containsExactly(a("20:00"), a("20:10"));
        }

        @Test
        void turnoQueCruzaLaMedianocheUtc() {
            FranjaHoraria franja = new FranjaHoraria(
                    Instant.parse("2026-11-15T23:30:00Z"), Instant.parse("2026-11-16T00:30:00Z"));

            assertThat(franja.muestras(MEDIA_HORA)).containsExactly(
                    Instant.parse("2026-11-15T23:30:00Z"),
                    Instant.parse("2026-11-16T00:00:00Z"),
                    Instant.parse("2026-11-16T00:30:00Z"));
        }

        @Test
        void pasoNuloCeroONegativoEsInvalido() {
            FranjaHoraria franja = franja("20:00", "21:00");

            assertThatThrownBy(() -> franja.muestras(null)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> franja.muestras(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> franja.muestras(Duration.ofMinutes(-30)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void laListaNoSePuedeModificar() {
            assertThatThrownBy(() -> franja("20:00", "21:00").muestras(MEDIA_HORA).add(a("22:00")))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Test
    void dosFranjasConLosMismosInstantesSonIguales() {
        assertThat(franja("20:00", "21:00")).isEqualTo(franja("20:00", "21:00"));
    }
}

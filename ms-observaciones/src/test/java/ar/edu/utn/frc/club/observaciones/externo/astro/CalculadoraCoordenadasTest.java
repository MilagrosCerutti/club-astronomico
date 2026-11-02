package ar.edu.utn.frc.club.observaciones.externo.astro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;

class CalculadoraCoordenadasTest {
    private final CalculadoraCoordenadas calculadora = new CalculadoraCoordenadas();

    @Test
    void unObjetoEnElMeridianoLocalEstaEnElCenit() {
        // En J2000 GMST = 280,46061837°. En latitud cero, un objeto con esa RA y Dec 0° está en el cenit.
        double elevacion = calculadora.elevacionGrados(280.46061837, 0,
                new CoordenadasSitio(0, 0, 0), Instant.parse("2000-01-01T12:00:00Z"));

        assertThat(elevacion).isCloseTo(90.0, org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    void coincideConHorizonsParaMarteDentroDeMedioGrado() {
        // Horizons API, 04/11/2026 08:30 UTC, sitio inicial -34.6037/-58.3816/0: RA 09:31:29.95,
        // DEC +16:25:33.9 y elevación 31.402938°. Este cálculo da aproximadamente 31.472°.
        double elevacion = calculadora.elevacionGrados(142.8747916667, 16.4260833333,
                new CoordenadasSitio(-34.6037, -58.3816, 0), Instant.parse("2026-11-04T08:30:00Z"));

        assertThat(elevacion).isCloseTo(31.402938, org.assertj.core.data.Offset.offset(0.5));
    }
    @Test
    void rechazaAscensionRectaDeclinacionYSitioInvalidos() {
        CoordenadasSitio sitio = new CoordenadasSitio(-34.6, -58.4, 0);
        assertThatThrownBy(() -> calculadora.elevacionGrados(360, 0, sitio, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculadora.elevacionGrados(0, 91, sitio, Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculadora.elevacionGrados(0, 0, null, Instant.EPOCH))
                .isInstanceOf(NullPointerException.class);
    }
}
package ar.edu.utn.frc.club.socios.suspension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;

/**
 * Decisión 0012, punto 5: vigente si desde <= ahora < hasta. Fechas del ejemplo elegibilidad-suspendido
 * del contrato de socios.
 */
class SuspensionTest {

    private static final Instant DESDE = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant HASTA = Instant.parse("2026-12-01T12:00:00Z");

    private static final Socio SUSPENDIDO = new Socio("55555555-5555-5555-5555-555555555555", "Socio Suspendido",
            CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);

    private final Suspension suspension = new Suspension(SUSPENDIDO, DESDE, HASTA);

    @Test
    void estaVigenteEnElInstanteDesde() {
        assertThat(suspension.estaVigente(DESDE)).isTrue();
    }

    @Test
    void noEstaVigenteEnElInstanteHasta() {
        assertThat(suspension.estaVigente(HASTA)).isFalse();
    }

    @Test
    void estaVigenteUnNanosegundoAntesDeHasta() {
        assertThat(suspension.estaVigente(HASTA.minusNanos(1))).isTrue();
    }

    @Test
    void noEstaVigenteAntesDeDesde() {
        assertThat(suspension.estaVigente(DESDE.minusNanos(1))).isFalse();
    }

    @Test
    void desdeIgualAHastaNoSePuedeCrear() {
        assertThatThrownBy(() -> new Suspension(SUSPENDIDO, DESDE, DESDE))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
    }

    @Test
    void desdePosteriorAHastaNoSePuedeCrear() {
        assertThatThrownBy(() -> new Suspension(SUSPENDIDO, HASTA, DESDE))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
    }
}

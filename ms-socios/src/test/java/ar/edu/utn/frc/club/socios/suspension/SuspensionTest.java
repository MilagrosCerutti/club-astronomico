package ar.edu.utn.frc.club.socios.suspension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;

/**
 * Decisión 0012, punto 5: vigente si desde <= ahora < hasta. Fechas del ejemplo elegibilidad-suspendido
 * del contrato de socios. Abajo, la suspensión automática de R4 (punto 3), con fechas de los ejemplos de inasistencias.
 */
class SuspensionTest {

    private static final Instant DESDE = Instant.parse("2026-11-01T12:00:00Z");
    private static final Instant HASTA = Instant.parse("2026-12-01T12:00:00Z");

    /** La fecha de inasistencia-pedido, para la suspensión automática. */
    private static final Instant FECHA = Instant.parse("2026-11-15T02:00:00Z");
    private static final Duration TREINTA_DIAS = Duration.ofDays(30);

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

    // Suspensión automática de R4 (decisión 0012, punto 3)

    /** Ejemplo inasistencia-tercera: un cierre, con la inasistencia en el pasado. Empieza en su fecha. */
    @Test
    void enUnCierreEmpiezaEnLaFechaDeLaInasistencia() {
        Suspension automatica = Suspension.porInasistencias(SUSPENDIDO, FECHA,
                Instant.parse("2026-11-15T05:00:00Z"), TREINTA_DIAS);

        assertThat(automatica.getDesde()).isEqualTo(FECHA);
        assertThat(automatica.getHasta()).isEqualTo(Instant.parse("2026-12-15T02:00:00Z"));
    }

    /**
     * Ejemplo inasistencia-tercera-cancelacion-tardia: el turno es dentro de 2 h. Empieza ahora, así está vigente
     * desde que se crea; el fin igual se cuenta desde la fecha.
     */
    @Test
    void enUnaCancelacionTardiaEmpiezaAhoraYEstaVigenteDesdeQueSeCrea() {
        Instant ahora = Instant.parse("2026-11-15T00:00:00Z");

        Suspension automatica = Suspension.porInasistencias(SUSPENDIDO, FECHA, ahora, TREINTA_DIAS);

        assertThat(automatica.getDesde()).isEqualTo(ahora);
        assertThat(automatica.getHasta()).isEqualTo(Instant.parse("2026-12-15T02:00:00Z"));
        assertThat(automatica.estaVigente(ahora)).isTrue();
    }

    @Test
    void conLaFechaIgualAAhoraEmpiezaEnLaFecha() {
        assertThat(Suspension.porInasistencias(SUSPENDIDO, FECHA, FECHA, TREINTA_DIAS).getDesde()).isEqualTo(FECHA);
    }

    /** 30 × 24 h exactas desde la fecha, sin días de calendario. */
    @Test
    void elFinEsLaFechaMasTreintaVecesVeinticuatroHoras() {
        Suspension automatica = Suspension.porInasistencias(SUSPENDIDO, FECHA, FECHA.plusSeconds(1), TREINTA_DIAS);

        assertThat(Duration.between(FECHA, automatica.getHasta())).isEqualTo(Duration.ofHours(30 * 24));
    }

    /** Usa el constructor: FranjaHoraria sigue validando. Con duración 0, desde y hasta coinciden. */
    @Test
    void conDuracionCeroFranjaHorariaLaRechaza() {
        assertThatThrownBy(() -> Suspension.porInasistencias(SUSPENDIDO, FECHA, FECHA.plusSeconds(1), Duration.ZERO))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
    }
}

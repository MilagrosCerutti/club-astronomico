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

    // Levantar (decisión 0023, punto 6; 0012, punto 5 completado por la 0023)

    @Test
    void unaSuspensionNuevaNoEstaLevantada() {
        assertThat(suspension.getLevantadaEn()).isNull();
    }

    /** Valor límite: en el mismo instante en que se levanta ya no está vigente. */
    @Test
    void levantarUnaVigenteLaCortaEnEseMismoInstante() {
        Instant ahora = DESDE.plus(Duration.ofDays(5));

        suspension.levantar(ahora);

        assertThat(suspension.getLevantadaEn()).isEqualTo(ahora);
        assertThat(suspension.estaVigente(ahora.minusNanos(1))).isTrue();
        assertThat(suspension.estaVigente(ahora)).isFalse();
        assertThat(suspension.estaVigente(HASTA.minusNanos(1))).isFalse();
        assertThat(suspension.getDesde()).isEqualTo(DESDE);
        assertThat(suspension.getHasta()).isEqualTo(HASTA);
    }

    /** El caso que llevó a usar levantadaEn: acortar hasta a desde sería una franja vacía, que FranjaHoraria rechaza. */
    @Test
    void levantarEnElMismoInstanteDelDesdeFunciona() {
        suspension.levantar(DESDE);

        assertThat(suspension.getLevantadaEn()).isEqualTo(DESDE);
        assertThat(suspension.estaVigente(DESDE)).isFalse();
    }

    @Test
    void levantarUnaQueTodaviaNoEmpezoHaceQueNuncaEsteVigente() {
        Instant antes = DESDE.minus(Duration.ofDays(2));

        suspension.levantar(antes);

        assertThat(suspension.getLevantadaEn()).isEqualTo(antes);
        assertThat(suspension.estaVigente(DESDE)).isFalse();
        assertThat(suspension.estaVigente(DESDE.plus(Duration.ofDays(10)))).isFalse();
    }

    /** Valor límite: en el instante hasta ya venció, así que no cambia nada. */
    @Test
    void levantarEnElInstanteHastaNoCambiaNada() {
        suspension.levantar(HASTA);

        assertThat(suspension.getLevantadaEn()).isNull();
    }

    @Test
    void levantarUnaVencidaNoCambiaNada() {
        suspension.levantar(HASTA.plus(Duration.ofDays(1)));

        assertThat(suspension.getLevantadaEn()).isNull();
    }

    /** Un segundo DELETE no la mueve: se conserva el primer instante. */
    @Test
    void levantarDosVecesConservaElPrimerInstante() {
        Instant primera = DESDE.plus(Duration.ofDays(1));

        suspension.levantar(primera);
        suspension.levantar(primera.plus(Duration.ofDays(1)));

        assertThat(suspension.getLevantadaEn()).isEqualTo(primera);
    }

    /** Si se consulta un instante anterior al levantamiento, en ese instante sí estaba vigente. */
    @Test
    void antesDelInstanteEnQueSeLevantoEstabaVigente() {
        Instant levantada = DESDE.plus(Duration.ofDays(5));
        suspension.levantar(levantada);

        assertThat(suspension.estaVigente(DESDE)).isTrue();
        assertThat(suspension.estaVigente(levantada.minusSeconds(1))).isTrue();
    }
}

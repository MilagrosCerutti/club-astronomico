package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;

/** Cómo nace una reserva (decisión 0008, punto 1). Las transiciones se prueban en ReservaEstadosTest. */
class ReservaTest {

    private static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";
    private static final Instant CREADA_EN = Instant.parse("2026-11-10T21:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"),
            Instant.parse("2026-11-15T04:00:00Z"));

    private static Reserva nueva() {
        return new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, CREADA_EN);
    }

    @Test
    void naceCondicionalConLosDatosDelPedido() {
        Reserva reserva = nueva();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getSocioId()).isEqualTo(SOCIO_PLENO);
        assertThat(reserva.getCategoriaSocio()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(reserva.getEquipoId()).isEqualTo(3L);
        assertThat(reserva.getObjetoId()).isEqualTo(6L);
        assertThat(reserva.getSitioId()).isEqualTo(1L);
        assertThat(reserva.getCreadaEn()).isEqualTo(CREADA_EN);
    }

    @Test
    void naceSinNadaDeLoQueLlegaDespues() {
        Reserva reserva = nueva();

        assertThat(reserva.getId()).isNull();
        assertThat(reserva.getEstadoAnterior()).isNull();
        assertThat(reserva.getAdvertencias()).isEmpty();
        assertThat(reserva.getMotivoCancelacion()).isNull();
        assertThat(reserva.isCierreAutomatico()).isFalse();
        assertThat(reserva.getAsistio()).isNull();
        assertThat(reserva.getHorasUso()).isNull();
        assertThat(reserva.getUltimaEvaluacion()).isNull();
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    /** Se guardan inicio y fin, y getFranja() devuelve la misma franja de commons. */
    @Test
    void getFranjaDevuelveLaFranjaDelPedido() {
        assertThat(nueva().getFranja()).isEqualTo(FRANJA);
    }

    /** Las advertencias cambian solo por los métodos de A.6, nunca por el getter. */
    @Test
    void lasAdvertenciasNoSePuedenModificarPorFuera() {
        assertThatThrownBy(() -> nueva().getAdvertencias().add(Advertencia.RIESGO_ROCIO))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void losDatosObligatoriosNoPuedenSerNull() {
        assertThatNullPointerException()
                .isThrownBy(() -> new Reserva(null, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, CREADA_EN));
        assertThatNullPointerException()
                .isThrownBy(() -> new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, null, 6L, 1L, FRANJA, CREADA_EN));
        assertThatNullPointerException()
                .isThrownBy(() -> new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, null, CREADA_EN));
        assertThatNullPointerException()
                .isThrownBy(() -> new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, null));
    }
}

package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * Reservas y evaluaciones para los tests. Llega a cada estado usando solo los métodos públicos de Reserva,
 * como lo haría el código real: no hay setters ni reflexión, así que los tests no tienen una puerta trasera.
 * Datos de la sección 2.8 del plan: socio.pleno, Dobson 200 mm A (3), M42 (6), sitio del club (1).
 */
public final class ReservasDePrueba {

    public static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";
    public static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");
    public static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"),
            Instant.parse("2026-11-15T04:00:00Z"));

    private ReservasDePrueba() {
    }

    /** Recién construida: CONDICIONAL, sin evaluación (decisión 0008, punto 1). */
    public static Reserva nueva() {
        return nueva(3L, FRANJA);
    }

    public static Reserva nueva(Long equipoId, FranjaHoraria franja) {
        return new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, equipoId, 6L, 1L, franja, AHORA);
    }

    /** Desde CONFIRMADA para REACOMODO_PENDIENTE, CANCELADA y FINALIZADA. */
    public static Reserva enEstado(EstadoReserva estado) {
        return enEstado(estado, 3L, FRANJA);
    }

    public static Reserva enEstado(EstadoReserva estado, Long equipoId, FranjaHoraria franja) {
        Reserva reserva = nueva(equipoId, franja);
        switch (estado) {
            case CONDICIONAL -> reserva.dejarCondicional(cieloSinVerificar());
            case CONFIRMADA -> reserva.confirmar(factible());
            case REACOMODO_PENDIENTE -> {
                reserva.confirmar(factible());
                reserva.pasarAReacomodo();
            }
            case CANCELADA -> {
                reserva.confirmar(factible());
                reserva.cancelar(MotivoCancelacion.SOCIO);
            }
            case FINALIZADA -> {
                reserva.confirmar(factible());
                reserva.finalizar(true, 2.0);
            }
        }
        return reserva;
    }

    public static ResultadoEvaluacion factible(Advertencia... advertencias) {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(advertencias), true, true, AHORA);
    }

    /** Horizons no respondió: CONDICIONAL con CIELO_SIN_VERIFICAR (A.6). */
    public static ResultadoEvaluacion cieloSinVerificar() {
        return new ResultadoEvaluacion(Veredicto.CIELO_SIN_VERIFICAR, null, null, "Horizons no respondió",
                List.of(Advertencia.CIELO_SIN_VERIFICAR), false, true, AHORA);
    }
}

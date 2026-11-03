package ar.edu.utn.frc.club.observaciones.cierre;

import java.time.Instant;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Reservas para los tests del cierre, armadas solo con los métodos públicos de Reserva. ReservasDePrueba hace lo
 * mismo, pero es privada del paquete de D. Datos del plan 2.8: socio.pleno, Dobson 200 mm A (3), M42 (6), sitio 1.
 */
final class CierreDePrueba {

    static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";
    static final Long EQUIPO = 3L;
    static final Instant CREADA_EN = Instant.parse("2026-11-01T12:00:00Z");

    private CierreDePrueba() {
    }

    static Reserva enEstado(EstadoReserva estado, FranjaHoraria franja) {
        return enEstado(estado, franja, SOCIO_PLENO);
    }

    static Reserva enEstado(EstadoReserva estado, FranjaHoraria franja, String socioId) {
        Reserva reserva = new Reserva(socioId, CategoriaSocio.PLENO, EQUIPO, 6L, 1L, franja, CREADA_EN);
        switch (estado) {
            case CONDICIONAL -> reserva.dejarCondicional(evaluacion(Veredicto.CIELO_SIN_VERIFICAR, Advertencia.CIELO_SIN_VERIFICAR));
            case CONFIRMADA -> reserva.confirmar(evaluacion(Veredicto.FACTIBLE, Advertencia.RIESGO_ROCIO));
            case REACOMODO_PENDIENTE -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, Advertencia.RIESGO_ROCIO));
                reserva.pasarAReacomodo();
            }
            case CANCELADA -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, Advertencia.RIESGO_ROCIO));
                reserva.cancelar(MotivoCancelacion.SOCIO);
            }
            case FINALIZADA -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, Advertencia.RIESGO_ROCIO));
                reserva.finalizar(true, 2.0);
            }
        }
        return reserva;
    }

    private static ResultadoEvaluacion evaluacion(Veredicto veredicto, Advertencia advertencia) {
        return new ResultadoEvaluacion(veredicto, null, null, null, List.of(advertencia),
                veredicto == Veredicto.FACTIBLE, true, CREADA_EN);
    }
}

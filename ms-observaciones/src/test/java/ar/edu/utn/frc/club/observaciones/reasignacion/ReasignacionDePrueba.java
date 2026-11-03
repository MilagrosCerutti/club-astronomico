package ar.edu.utn.frc.club.observaciones.reasignacion;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.Elegibilidad;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Datos para los tests de la reasignación, armados solo con los métodos públicos de Reserva. Del plan 2.8: socio.pleno,
 * Dobson 200 mm A (3) y B (4), M42 (6), sitio 1. El turno es futuro respecto de AHORA.
 */
final class ReasignacionDePrueba {

    static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");
    static final FranjaHoraria TURNO =
            new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z"));
    static final String SOCIO = "22222222-2222-2222-2222-222222222222";
    static final Long ROTO = 3L;
    static final Long DOBSON_B_ID = 4L;
    static final Equipo DOBSON_A_ROTO = equipo(ROTO, "Dobson 200 mm A", EstadoEquipo.FUERA_DE_SERVICIO);
    static final Equipo DOBSON_A_OPERATIVO = equipo(ROTO, "Dobson 200 mm A", EstadoEquipo.OPERATIVO);
    static final Equipo DOBSON_B = equipo(DOBSON_B_ID, "Dobson 200 mm B", EstadoEquipo.OPERATIVO);

    private ReasignacionDePrueba() {
    }

    static Equipo equipo(Long id, String nombre, EstadoEquipo estado) {
        return new Equipo(id, nombre, TipoEquipo.TELESCOPIO, estado, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0);
    }

    static Elegibilidad habilitado() {
        return new Elegibilidad(SOCIO, true, true, null, true, CategoriaSocio.PLENO, 2);
    }

    static Reserva enEstado(EstadoReserva estado) {
        return enEstado(estado, TURNO);
    }

    static Reserva enEstado(EstadoReserva estado, FranjaHoraria turno) {
        return enEstado(estado, ROTO, turno);
    }

    static Reserva enEstado(EstadoReserva estado, Long equipoId, FranjaHoraria turno) {
        Reserva reserva = new Reserva(SOCIO, CategoriaSocio.PLENO, equipoId, 6L, 1L, turno, AHORA);
        switch (estado) {
            case CONDICIONAL -> reserva.dejarCondicional(evaluacion(Veredicto.CIELO_SIN_VERIFICAR, false));
            case CONFIRMADA -> reserva.confirmar(evaluacion(Veredicto.FACTIBLE, true));
            case REACOMODO_PENDIENTE -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, true));
                reserva.pasarAReacomodo();
            }
            case CANCELADA -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, true));
                reserva.cancelar(MotivoCancelacion.SOCIO);
            }
            case FINALIZADA -> {
                reserva.confirmar(evaluacion(Veredicto.FACTIBLE, true));
                reserva.finalizar(true, 2.0);
            }
        }
        return reserva;
    }

    /** Otro turno, contiguo al anterior, para tener más de una reserva del mismo equipo. */
    static FranjaHoraria turnoSiguiente(FranjaHoraria turno) {
        return new FranjaHoraria(turno.fin(), turno.fin().plus(Duration.ofHours(1)));
    }

    private static ResultadoEvaluacion evaluacion(Veredicto veredicto, boolean cieloVerificado) {
        List<Advertencia> advertencias = cieloVerificado ? List.of() : List.of(Advertencia.CIELO_SIN_VERIFICAR);
        return new ResultadoEvaluacion(veredicto, null, null, null, advertencias, cieloVerificado, true, AHORA);
    }
}

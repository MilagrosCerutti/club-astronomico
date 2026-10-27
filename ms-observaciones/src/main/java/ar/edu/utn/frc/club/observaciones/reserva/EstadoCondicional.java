package ar.edu.utn.frc.club.observaciones.reserva;

import java.util.Set;

/**
 * CONDICIONAL: falta verificar el cielo o el clima, o el turno está fuera del alcance del pronóstico (R12).
 * Es también el estado en que nace una reserva (decisión 0008, punto 1).
 */
final class EstadoCondicional implements EstadoReservaState {

    /** R15 (el socio), R14 (clima) y proceso B, paso 2 (el cielo no lo permite). Decisión 0008, punto 5. */
    private static final Set<MotivoCancelacion> MOTIVOS =
            Set.of(MotivoCancelacion.SOCIO, MotivoCancelacion.CLIMA, MotivoCancelacion.NO_VIABLE);

    @Override
    public EstadoReserva valor() {
        return EstadoReserva.CONDICIONAL;
    }

    /** Al crear, al modificar, o cuando la reevaluación completa la verificación. */
    @Override
    public EstadoReserva confirmar() {
        return EstadoReserva.CONFIRMADA;
    }

    /** Al crear o al modificar. */
    @Override
    public EstadoReserva dejarCondicional() {
        return EstadoReserva.CONDICIONAL;
    }

    @Override
    public EstadoReserva modificar() {
        return EstadoReserva.CONDICIONAL;
    }

    @Override
    public EstadoReserva registrarEvaluacion() {
        return EstadoReserva.CONDICIONAL;
    }

    /** El equipo deja de estar operativo (proceso C). */
    @Override
    public EstadoReserva pasarAReacomodo() {
        return EstadoReserva.REACOMODO_PENDIENTE;
    }

    @Override
    public EstadoReserva cancelar(MotivoCancelacion motivo) {
        if (!MOTIVOS.contains(motivo)) {
            throw EstadoReservaState.transicionInvalida("cancelar por " + motivo, valor());
        }
        return EstadoReserva.CANCELADA;
    }

    /** R12: una CONDICIONAL al llegar el turno se usa y se cierra normalmente. */
    @Override
    public EstadoReserva finalizar() {
        return EstadoReserva.FINALIZADA;
    }

    /** Cierre automático 24 h después del turno (proceso B, paso 6). */
    @Override
    public EstadoReserva finalizarAutomaticamente() {
        return EstadoReserva.FINALIZADA;
    }
}

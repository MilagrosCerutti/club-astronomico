package ar.edu.utn.frc.club.observaciones.reserva;

import java.util.Set;

/** CONFIRMADA: el cielo y el clima se verificaron y el turno cumple (dominio §11). */
final class EstadoConfirmada implements EstadoReservaState {

    /** R15 (el socio) y R14 (clima en las últimas 24 h). Decisión 0008, punto 5. */
    private static final Set<MotivoCancelacion> MOTIVOS = Set.of(MotivoCancelacion.SOCIO, MotivoCancelacion.CLIMA);

    @Override
    public EstadoReserva valor() {
        return EstadoReserva.CONFIRMADA;
    }

    /** Modificación por el socio (proceso A, pasos 2 a 7). */
    @Override
    public EstadoReserva confirmar() {
        return EstadoReserva.CONFIRMADA;
    }

    /** Solo al modificar: la reevaluación nunca la llama sobre una CONFIRMADA (decisión 0008, punto 6). */
    @Override
    public EstadoReserva dejarCondicional() {
        return EstadoReserva.CONDICIONAL;
    }

    @Override
    public EstadoReserva modificar() {
        return EstadoReserva.CONFIRMADA;
    }

    @Override
    public EstadoReserva registrarEvaluacion() {
        return EstadoReserva.CONFIRMADA;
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

    /** Cierre de sesión (proceso C). */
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

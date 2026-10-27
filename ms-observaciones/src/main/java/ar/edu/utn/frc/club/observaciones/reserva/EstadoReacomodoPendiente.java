package ar.edu.utn.frc.club.observaciones.reserva;

import java.util.Objects;
import java.util.Set;

/**
 * REACOMODO_PENDIENTE: el equipo dejó de estar operativo y se busca un equivalente (proceso C, R16).
 * No se puede cerrar, modificar ni reasignar a mano; tampoco se vuelve a pasar a reacomodo (dominio §11).
 */
final class EstadoReacomodoPendiente implements EstadoReservaState {

    /** R15 (el socio, sin penalidad) y R16 (sin equivalente o turno empezado). Decisión 0008, punto 5. */
    private static final Set<MotivoCancelacion> MOTIVOS =
            Set.of(MotivoCancelacion.SOCIO, MotivoCancelacion.EQUIPO_NO_DISPONIBLE);

    @Override
    public EstadoReserva valor() {
        return EstadoReserva.REACOMODO_PENDIENTE;
    }

    /** Vuelve al estado que tenía: una CONDICIONAL reasignada sigue CONDICIONAL. */
    @Override
    public EstadoReserva reasignar(EstadoReserva anterior) {
        return Objects.requireNonNull(anterior, "anterior");
    }

    @Override
    public EstadoReserva cancelar(MotivoCancelacion motivo) {
        if (!MOTIVOS.contains(motivo)) {
            throw EstadoReservaState.transicionInvalida("cancelar por " + motivo, valor());
        }
        return EstadoReserva.CANCELADA;
    }
}

package ar.edu.utn.frc.club.observaciones.reasignacion;

import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/** Reasignación de reservas de un equipo que dejó de estar operativo (Anexo A.6, dueña B). Contrato creado por D en la Fase 1. */
public interface ReasignacionService {

    /** Idempotente. */
    void procesarEquipoNoOperativo(Long equipoId);

    /** REACOMODO_PENDIENTE desde la reevaluación. */
    void reintentar(Reserva reserva);
}

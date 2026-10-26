package ar.edu.utn.frc.club.observaciones.reserva;

/**
 * Estado de la reserva para la base y el JSON (Anexo A.2). Las transiciones las decide el patrón State
 * (interfaz EstadoReservaState, tarea 2 de D): nadie asigna este valor a mano.
 */
public enum EstadoReserva {
    CONFIRMADA,
    CONDICIONAL,
    REACOMODO_PENDIENTE,
    CANCELADA,
    FINALIZADA
}

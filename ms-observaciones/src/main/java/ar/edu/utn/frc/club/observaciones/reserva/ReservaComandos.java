package ar.edu.utn.frc.club.observaciones.reserva;

/**
 * Guarda las reservas que cambia B en la reasignación y el cierre (Anexo A.6).
 * Solo depende del repositorio, para que no haya ciclos entre beans (plan 1).
 */
public interface ReservaComandos {

    Reserva guardar(Reserva reserva);
}

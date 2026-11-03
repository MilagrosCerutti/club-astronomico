package ar.edu.utn.frc.club.observaciones.reserva;

/**
 * Guarda las reservas que cambian B en la reasignación y el cierre (Anexo A.6), y D en la reevaluación (decisión 0020).
 * Solo depende del repositorio, para que no haya ciclos entre beans (plan 1). Si la reserva cambió desde que se leyó,
 * @Version hace fallar el guardado con OptimisticLockingFailureException en lugar de pisar el otro cambio.
 */
public interface ReservaComandos {

    Reserva guardar(Reserva reserva);
}

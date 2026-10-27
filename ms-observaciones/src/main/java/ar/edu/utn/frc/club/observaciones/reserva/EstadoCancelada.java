package ar.edu.utn.frc.club.observaciones.reserva;

/** CANCELADA: estado final (dominio §11). No sobrescribe nada: toda operación da 409. */
final class EstadoCancelada implements EstadoReservaState {

    @Override
    public EstadoReserva valor() {
        return EstadoReserva.CANCELADA;
    }
}

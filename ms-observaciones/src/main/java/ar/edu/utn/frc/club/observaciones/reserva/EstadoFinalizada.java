package ar.edu.utn.frc.club.observaciones.reserva;

/** FINALIZADA: estado final (dominio §11). No sobrescribe nada: toda operación da 409. */
final class EstadoFinalizada implements EstadoReservaState {

    @Override
    public EstadoReserva valor() {
        return EstadoReserva.FINALIZADA;
    }
}

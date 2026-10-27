package ar.edu.utn.frc.club.observaciones.reserva;

import org.springframework.stereotype.Component;

/**
 * Guarda las reservas que cambia B en el cierre y la reasignación. Solo depende del repositorio (plan 1).
 * Sin @Profile y sin fake, como ReservaConsultasImpl (decisión 0008, punto 2).
 */
@Component
public class ReservaComandosImpl implements ReservaComandos {

    private final ReservaRepository repositorio;

    public ReservaComandosImpl(ReservaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public Reserva guardar(Reserva reserva) {
        return repositorio.save(reserva);
    }
}

package ar.edu.utn.frc.club.observaciones.reserva;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * FALSA (plan 2.5): no guarda nada y devuelve la misma reserva. Se borra cuando D escriba la real
 * con @Profile("!fake") (tarea 2).
 */
@Component
@Profile("fake")
public class FakeReservaComandos implements ReservaComandos {

    @Override
    public Reserva guardar(Reserva reserva) {
        return reserva;
    }
}

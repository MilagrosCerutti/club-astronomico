package ar.edu.utn.frc.club.observaciones.reasignacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * FALSA (plan 2.5): no reasigna nada, solo deja constancia en el log. Se borra cuando B escriba la real
 * con @Profile("!fake").
 */
@Component
@Profile("fake")
public class FakeReasignacionService implements ReasignacionService {

    private static final Logger log = LoggerFactory.getLogger(FakeReasignacionService.class);

    @Override
    public void procesarEquipoNoOperativo(Long equipoId) {
        log.info("[fake] Reasignar las reservas futuras del equipo {}", equipoId);
    }

    @Override
    public void reintentar(Reserva reserva) {
        log.info("[fake] Reintentar la reasignación de una reserva en REACOMODO_PENDIENTE");
    }
}

package ar.edu.utn.frc.club.observaciones.noche;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * FALSA (plan 2.5): no cambia ninguna noche, solo deja constancia en el log. Se mantiene junto a la real
 * (NochePublicaServiceImpl, @Profile("!fake")), porque B programa contra ella (decisión 0019, punto 2).
 */
@Component
@Profile("fake")
public class FakeNochePublicaService implements NochePublicaService {

    private static final Logger log = LoggerFactory.getLogger(FakeNochePublicaService.class);

    @Override
    public void quitarEquipo(Long equipoId) {
        log.info("[fake] Quitar el equipo {} de las noches programadas (R20)", equipoId);
    }

    @Override
    public void evaluarNochesProximas() {
        log.info("[fake] Evaluar el clima de las noches próximas (R19)");
    }

    @Override
    public void finalizarNochesTerminadas() {
        log.info("[fake] Finalizar las noches terminadas");
    }
}

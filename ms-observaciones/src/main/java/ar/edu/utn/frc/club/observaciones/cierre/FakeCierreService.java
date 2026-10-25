package ar.edu.utn.frc.club.observaciones.cierre;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * FALSA (plan 2.5): no cierra nada, solo deja constancia en el log. Se borra cuando B escriba la real
 * con @Profile("!fake").
 */
@Component
@Profile("fake")
public class FakeCierreService implements CierreService {

    private static final Logger log = LoggerFactory.getLogger(FakeCierreService.class);

    @Override
    public void cerrarAutomaticamente(Instant ahora) {
        log.info("[fake] Cierre automático de las reservas terminadas antes de {} menos 24 h", ahora);
    }
}

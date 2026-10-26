package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * FALSA (plan 2.5): como si no hubiera ninguna noche pública. Se borra cuando A escriba la real
 * con @Profile("!fake").
 */
@Component
@Profile("fake")
public class FakeNocheConsultas implements NocheConsultas {

    @Override
    public boolean equipoComprometido(Long equipoId, FranjaHoraria franja) {
        return false;
    }

    @Override
    public boolean instructorComprometido(String instructorSub, FranjaHoraria franja) {
        return false;
    }
}

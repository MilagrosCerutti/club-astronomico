package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * FALSA (plan 2.5): como si no hubiera ninguna reserva. Se borra cuando D escriba la real
 * con @Profile("!fake") (tarea 2).
 */
@Component
@Profile("fake")
public class FakeReservaConsultas implements ReservaConsultas {

    @Override
    public boolean equipoTieneReservaActiva(Long equipoId, FranjaHoraria franja, Long excluirReservaId) {
        return false;
    }

    @Override
    public List<Reserva> futurasActivasDeEquipo(Long equipoId) {
        return List.of();
    }

    @Override
    public List<Reserva> pendientesDeCierre(Instant finAnteriorA) {
        return List.of();
    }
}

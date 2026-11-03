package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;
import java.util.Objects;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * ACOTADA (acuerdo con B): ninguno de los tres métodos aplica todavía su regla. quitarEquipo no hace nada si el
 * equipo no está en ninguna noche programada sin terminar, y si está, lanza UnsupportedOperationException en lugar
 * de ignorarlo. R19 y la finalización lanzan siempre: la reevaluación los atrapa en su paso y sigue. Las reglas
 * llegan con la tarea de noches. Con @Profile("!fake") y el fake se mantiene (decisión 0006, punto 7).
 */
@Service
@Profile("!fake")
public class NochePublicaServiceImpl implements NochePublicaService {

    private final NochePublicaRepository repositorio;
    private final Clock reloj;

    public NochePublicaServiceImpl(NochePublicaRepository repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /**
     * "Futura" = todavía no terminó (fin > ahora), no "todavía no empezó": como la reevaluación es horaria, una
     * noche ya empezada puede seguir PROGRAMADA y usar el equipo, y ante la duda tiene que lanzar. R20 no se aplica
     * a una noche en CHARLA.
     */
    @Override
    public void quitarEquipo(Long equipoId) {
        Objects.requireNonNull(equipoId, "equipoId");
        if (repositorio.existeSinTerminarConEquipo(equipoId, EstadoNoche.PROGRAMADA, reloj.instant())) {
            throw new UnsupportedOperationException("R20 todavía no está implementada: el equipo " + equipoId
                    + " está asignado a una noche programada que no terminó");
        }
    }

    @Override
    public void evaluarNochesProximas() {
        throw new UnsupportedOperationException(
                "R19 todavía no está implementada: no se evalúa el clima de las noches próximas");
    }

    @Override
    public void finalizarNochesTerminadas() {
        throw new UnsupportedOperationException(
                "El proceso D, paso 6, todavía no está implementado: las noches terminadas no pasan a FINALIZADA");
    }
}

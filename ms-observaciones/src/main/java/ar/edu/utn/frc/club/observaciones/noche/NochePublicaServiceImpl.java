package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * finalizarNochesTerminadas ya aplica su regla. Los otros dos siguen ACOTADOS (acuerdo con B): quitarEquipo no hace nada
 * si el equipo no está en ninguna noche programada sin terminar, y si está, lanza UnsupportedOperationException en lugar
 * de ignorarlo. R19 lanza siempre: la reevaluación lo atrapa en su paso y sigue. Con @Profile("!fake") y el fake se
 * mantiene (0006-clientes-http-observaciones.md, punto 7).
 */
@Service
@Profile("!fake")
public class NochePublicaServiceImpl implements NochePublicaService {

    private static final Logger log = LoggerFactory.getLogger(NochePublicaServiceImpl.class);

    /** Proceso D, paso 6: en CHARLA también termina (0027-noches-r19-r20.md, punto 10). */
    private static final Set<EstadoNoche> PUEDEN_FINALIZAR = Set.of(EstadoNoche.PROGRAMADA, EstadoNoche.CHARLA);

    private final NochePublicaRepository repositorio;
    private final TransactionTemplate transaccion;
    private final Clock reloj;

    public NochePublicaServiceImpl(NochePublicaRepository repositorio, TransactionTemplate transaccion, Clock reloj) {
        this.repositorio = repositorio;
        this.transaccion = transaccion;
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

    /**
     * Una transacción corta por noche (0027-noches-r19-r20.md, punto 2). Si una falla, se registra y se sigue con las
     * demás, y la pasada siguiente la vuelve a ver (punto 11).
     */
    @Override
    public void finalizarNochesTerminadas() {
        for (Long id : repositorio.idsTerminadas(PUEDEN_FINALIZAR, reloj.instant())) {
            try {
                transaccion.executeWithoutResult(estado -> finalizar(id));
            } catch (RuntimeException e) {
                log.warn("La noche {} queda como estaba en esta pasada: no se pudo finalizar", id, e);
            }
        }
    }

    /** Con el bloqueo (0026-noches-inscripciones.md, punto 2). Se vuelve a mirar el estado: finalizar dos veces da 409. */
    private void finalizar(Long id) {
        repositorio.buscarBloqueada(id)
                .filter(noche -> noche.getEstado() != EstadoNoche.FINALIZADA)
                .ifPresent(NochePublica::finalizar);
    }
}

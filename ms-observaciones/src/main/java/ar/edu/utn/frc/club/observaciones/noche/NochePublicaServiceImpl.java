package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;

/**
 * R20, la revisión de equipos y la finalización ya aplican su regla. R19 sigue ACOTADO: después de la revisión, lanza
 * UnsupportedOperationException siempre, y la reevaluación lo atrapa en su paso y sigue. Con @Profile("!fake") y el fake
 * se mantiene (0006-clientes-http-observaciones.md, punto 7).
 */
@Service
@Profile("!fake")
public class NochePublicaServiceImpl implements NochePublicaService {

    private static final Logger log = LoggerFactory.getLogger(NochePublicaServiceImpl.class);

    static final String AVISO_VUELVE_A_LA_LISTA = "Se quitó un equipo y bajó el cupo: volviste a la lista de espera, en los primeros lugares";
    static final String AVISO_SIN_EQUIPOS = "La noche se quedó sin equipos y pasó a charla en el salón";

    /** Proceso D, paso 6: en CHARLA también termina (0027-noches-r19-r20.md, punto 10). */
    private static final Set<EstadoNoche> PUEDEN_FINALIZAR = Set.of(EstadoNoche.PROGRAMADA, EstadoNoche.CHARLA);

    private final NochePublicaRepository repositorio;
    private final InscripcionRepository inscripciones;
    private final AvisoService avisos;
    private final EquipamientoClient equipamiento;
    private final TransactionTemplate transaccion;
    private final Clock reloj;

    public NochePublicaServiceImpl(NochePublicaRepository repositorio, InscripcionRepository inscripciones,
                                   AvisoService avisos, EquipamientoClient equipamiento,
                                   TransactionTemplate transaccion, Clock reloj) {
        this.repositorio = repositorio;
        this.inscripciones = inscripciones;
        this.avisos = avisos;
        this.equipamiento = equipamiento;
        this.transaccion = transaccion;
        this.reloj = reloj;
    }

    /**
     * R20. Una transacción corta por noche (0027-noches-r19-r20.md, punto 2). Procesa todas y, si alguna falló, lanza al
     * final para que ms-equipamiento reintente (punto 11). Repetirlo es seguro (punto 8). Alcanza a las noches en curso:
     * "futura" es fin > ahora (punto 10).
     */
    @Override
    public void quitarEquipo(Long equipoId) {
        Objects.requireNonNull(equipoId, "equipoId");
        boolean huboFallas = false;
        for (Long id : repositorio.idsSinTerminarConEquipo(equipoId, EstadoNoche.PROGRAMADA, reloj.instant())) {
            try {
                transaccion.executeWithoutResult(estado -> aplicarR20(id, equipoId));
            } catch (RuntimeException e) {
                log.warn("No se pudo quitar el equipo {} de la noche {}", equipoId, id, e);
                huboFallas = true;
            }
        }
        if (huboFallas) {
            throw new IllegalStateException("No se pudo quitar el equipo " + equipoId + " de todas sus noches");
        }
    }

    /** Con el bloqueo (0026-noches-inscripciones.md, punto 2). Si mientras tanto pasó a CHARLA, R20 ya no se aplica. */
    private void aplicarR20(Long nocheId, Long equipoId) {
        repositorio.buscarBloqueada(nocheId)
                .filter(noche -> noche.getEstado() == EstadoNoche.PROGRAMADA)
                .ifPresent(noche -> {
                    noche.quitarEquipo(equipoId);
                    if (noche.getEstado() == EstadoNoche.CHARLA) {
                        avisarInscriptos(nocheId, AVISO_SIN_EQUIPOS);
                    } else {
                        devolverALaListaLasQueQuedanAfuera(noche);
                    }
                });
    }

    /** 0027-noches-r19-r20.md, punto 8: conservan su orden, y si no sobra nadie no pasa nada. */
    private void devolverALaListaLasQueQuedanAfuera(NochePublica noche) {
        inscripciones.findByNocheIdAndEstadoOrderByOrdenAsc(noche.getId(), EstadoInscripcion.CONFIRMADA).stream()
                .skip(noche.getCupo())
                .forEach(inscripcion -> {
                    inscripcion.volverAEspera();
                    avisos.avisarVisitante(inscripcion, AVISO_VUELVE_A_LA_LISTA);
                });
    }

    /** 0027-noches-r19-r20.md, punto 9: las CANCELADA no se enteran. */
    private void avisarInscriptos(Long nocheId, String mensaje) {
        inscripciones.findByNocheIdOrderByOrdenAsc(nocheId).stream()
                .filter(inscripcion -> inscripcion.getEstado() != EstadoInscripcion.CANCELADA)
                .forEach(inscripcion -> avisos.avisarVisitante(inscripcion, mensaje));
    }

    @Override
    public void evaluarNochesProximas() {
        revisarEquipos(reloj.instant());
        throw new UnsupportedOperationException(
                "R19 todavía no está implementada: no se evalúa el clima de las noches próximas");
    }

    /**
     * Proceso B, paso 7, antes de R19 (0027-noches-r19-r20.md, puntos 1 y 3): una consulta por equipo y por pasada, sin
     * transacción. Si un equipo no responde, se saltea en esta pasada y no se asume que se rompió (punto 4).
     */
    private void revisarEquipos(Instant ahora) {
        Set<Long> equipos = repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, ahora).stream()
                .flatMap(noche -> noche.getEquipos().stream())
                .map(EquipoAsignado::equipoId)
                .collect(Collectors.toCollection(TreeSet::new));
        for (Long equipoId : equipos) {
            try {
                if (equipamiento.obtenerEquipo(equipoId).estado() != EstadoEquipo.OPERATIVO) {
                    quitarEquipo(equipoId);
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo revisar el equipo {}: sus noches quedan como estaban en esta pasada", equipoId, e);
            }
        }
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

package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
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
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * R19, R20 y el fin de la noche (Anexo A.6, dueña A), que llaman la reevaluación de D y la reasignación de B. Las llamadas
 * remotas van siempre sin transacción, y cada noche se cambia en una transacción corta con su bloqueo
 * (0028-noches-r19-r20.md, punto 2). Con @Profile("!fake") y el fake se mantiene (punto 13).
 */
@Service
@Profile("!fake")
public class NochePublicaServiceImpl implements NochePublicaService {

    private static final Logger log = LoggerFactory.getLogger(NochePublicaServiceImpl.class);

    static final String AVISO_VUELVE_A_LA_LISTA = "Se quitó un equipo y bajó el cupo: volviste a la lista de espera, en los primeros lugares";
    static final String AVISO_SIN_EQUIPOS = "La noche se quedó sin equipos y pasó a charla en el salón";
    static final String AVISO_CLIMA_DESFAVORABLE = "El clima no acompaña: la noche pasó a charla en el salón";
    static final String AVISO_CLIMA_NO_CONFIRMADO = "Todavía no se pudo confirmar el clima de la noche";

    /** Proceso D, paso 6: en CHARLA también termina (0028-noches-r19-r20.md, punto 10). */
    private static final Set<EstadoNoche> PUEDEN_FINALIZAR = Set.of(EstadoNoche.PROGRAMADA, EstadoNoche.CHARLA);

    private final NochePublicaRepository repositorio;
    private final InscripcionRepository inscripciones;
    private final AvisoService avisos;
    private final EquipamientoClient equipamiento;
    private final EvaluadorFactibilidad evaluador;
    private final NochesProperties parametros;
    private final Long sitioPorDefecto;
    private final TransactionTemplate transaccion;
    private final Clock reloj;

    /** El sitio sale de un record propio, que exige la clave al arrancar (0028-noches-r19-r20.md, punto 12). */
    public NochePublicaServiceImpl(NochePublicaRepository repositorio, InscripcionRepository inscripciones,
                                   AvisoService avisos, EquipamientoClient equipamiento, EvaluadorFactibilidad evaluador,
                                   NochesProperties parametros,
                                   SitioNochesProperties sitio,
                                   TransactionTemplate transaccion, Clock reloj) {
        this.repositorio = repositorio;
        this.inscripciones = inscripciones;
        this.avisos = avisos;
        this.equipamiento = equipamiento;
        this.evaluador = evaluador;
        this.parametros = parametros;
        this.sitioPorDefecto = sitio.sitioPorDefecto();
        this.transaccion = transaccion;
        this.reloj = reloj;
    }

    /**
     * R20. Una transacción corta por noche (0028-noches-r19-r20.md, punto 2). Procesa todas y, si alguna falló, lanza al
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

    /** 0028-noches-r19-r20.md, punto 8: conservan su orden, y si no sobra nadie no pasa nada. */
    private void devolverALaListaLasQueQuedanAfuera(NochePublica noche) {
        inscripciones.findByNocheIdAndEstadoOrderByOrdenAsc(noche.getId(), EstadoInscripcion.CONFIRMADA).stream()
                .skip(noche.getCupo())
                .forEach(inscripcion -> {
                    inscripcion.volverAEspera();
                    avisos.avisarVisitante(inscripcion, AVISO_VUELVE_A_LA_LISTA);
                });
    }

    /** 0028-noches-r19-r20.md, puntos 6 y 9: las CANCELADA no se enteran. */
    private void avisarInscriptos(Long nocheId, String mensaje) {
        inscripciones.findByNocheIdOrderByOrdenAsc(nocheId).stream()
                .filter(inscripcion -> inscripcion.getEstado() != EstadoInscripcion.CANCELADA)
                .forEach(inscripcion -> avisos.avisarVisitante(inscripcion, mensaje));
    }

    /**
     * Proceso B, paso 7 (0028-noches-r19-r20.md, puntos 1 y 3): primero los equipos, y recién después se vuelven a leer
     * las noches, para que R19 vea lo que R20 cambió. El clima se consulta sin transacción; una noche que falla no corta a
     * las demás (punto 11).
     */
    @Override
    public void evaluarNochesProximas() {
        Instant ahora = reloj.instant();
        Map<Long, Equipo> operativos = revisarEquipos(ahora);
        repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, ahora).stream()
                .filter(noche -> faltaEvaluar(noche, ahora))
                .forEach(noche -> {
                    try {
                        evaluarClima(noche, operativos);
                    } catch (RuntimeException e) {
                        log.warn("La noche {} queda como estaba en esta pasada: no se pudo evaluar el clima", noche.getId(), e);
                    }
                });
    }

    /**
     * Una consulta por equipo y por pasada, sin transacción (0028-noches-r19-r20.md, punto 3). Devuelve los operativos que
     * respondieron. Si un equipo no responde, se saltea en esta pasada y no se asume que se rompió (punto 4).
     * <p>
     * Las dos fallas se atrapan por separado porque dejan las noches distintas, con el mismo criterio que
     * ReevaluacionService.revisarEquipos (documento 15 de D, sección 4):
     * <ul>
     *   <li>si falla la consulta del equipo, no se llamó a quitarEquipo y ninguna de sus noches cambió;</li>
     *   <li>si falla quitarEquipo, ya se guardaron todas las noches que no fallaron, antes o después de la que falló,
     *       cada una en su transacción (punto 11). La que falló sigue PROGRAMADA con el equipo, así que la pasada
     *       siguiente lo vuelve a encontrar y repite quitarEquipo, que se puede repetir (punto 8).</li>
     * </ul>
     * La causa exacta queda en la excepción, último argumento de cada WARN.
     */
    private Map<Long, Equipo> revisarEquipos(Instant ahora) {
        Map<Long, Equipo> operativos = new HashMap<>();
        Set<Long> equipos = repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, ahora).stream()
                .flatMap(noche -> noche.getEquipos().stream())
                .map(EquipoAsignado::equipoId)
                .collect(Collectors.toCollection(TreeSet::new));
        for (Long equipoId : equipos) {
            Equipo equipo;
            try {
                equipo = equipamiento.obtenerEquipo(equipoId);
            } catch (RuntimeException e) {
                log.warn("No se pudo revisar el equipo {}: sus noches quedan como estaban en esta pasada", equipoId, e);
                continue;
            }
            if (equipo.estado() == EstadoEquipo.OPERATIVO) {
                operativos.put(equipoId, equipo);
                continue;
            }
            try {
                quitarEquipo(equipoId);
            } catch (RuntimeException e) {
                log.warn("No se terminó de quitar el equipo {} de sus noches: las que ya se guardaron quedan así, "
                        + "y las demás se vuelven a revisar en las pasadas siguientes", equipoId, e);
            }
        }
        return operativos;
    }

    /** 0028-noches-r19-r20.md, punto 5: a 24 h exactas se evalúa (Anexo C.9), y a la hora del inicio ya no. */
    private boolean faltaEvaluar(NochePublica noche, Instant ahora) {
        Instant inicio = noche.getFranja().inicio();
        Instant limite = ahora.plus(Duration.ofHours(parametros.evaluacionClimaHoras()));
        return !noche.isClimaEvaluado() && ahora.isBefore(inicio) && !inicio.isAfter(limite);
    }

    /** Si falta el dato de un equipo, no se evalúa con un umbral incompleto (0028-noches-r19-r20.md, punto 4). */
    private void evaluarClima(NochePublica noche, Map<Long, Equipo> operativos) {
        Set<Long> equipos = idsDeEquipos(noche);
        if (!operativos.keySet().containsAll(equipos)) {
            log.warn("La noche {} no se evalúa en esta pasada: falta el dato de alguno de sus equipos", noche.getId());
            return;
        }
        double umbral = equipos.stream().mapToDouble(id -> operativos.get(id).umbralVientoKmh()).min().orElseThrow();
        Veredicto veredicto = evaluador.evaluarClima(
                new ContextoEvaluacion(null, sitioPorDefecto, noche.getFranja(), umbral)).veredicto();
        transaccion.executeWithoutResult(estado -> aplicarR19(noche.getId(), equipos, veredicto));
    }

    /** Con el bloqueo, y solo si la noche sigue igual (0028-noches-r19-r20.md, punto 7). */
    private void aplicarR19(Long nocheId, Set<Long> equiposLeidos, Veredicto veredicto) {
        repositorio.buscarBloqueada(nocheId)
                .filter(noche -> noche.getEstado() == EstadoNoche.PROGRAMADA && !noche.isClimaEvaluado()
                        && idsDeEquipos(noche).equals(equiposLeidos))
                .ifPresent(noche -> {
                    switch (veredicto) {
                        case FACTIBLE -> noche.registrarClimaFavorable();
                        case NO_FACTIBLE -> {
                            noche.registrarClimaDesfavorable();
                            avisarInscriptos(nocheId, AVISO_CLIMA_DESFAVORABLE);
                        }
                        default -> avisarUnaVezQueFaltanDatos(noche);
                    }
                });
    }

    /** 0028-noches-r19-r20.md, punto 6: nunca pasa a CHARLA sin un NO_FACTIBLE, y climaEvaluado no se marca. */
    private void avisarUnaVezQueFaltanDatos(NochePublica noche) {
        if (!noche.isAvisoClimaNoConfirmado()) {
            noche.registrarAvisoClimaNoConfirmado();
            avisarInscriptos(noche.getId(), AVISO_CLIMA_NO_CONFIRMADO);
        }
    }

    private static Set<Long> idsDeEquipos(NochePublica noche) {
        return noche.getEquipos().stream().map(EquipoAsignado::equipoId).collect(Collectors.toSet());
    }

    /**
     * Una transacción corta por noche (0028-noches-r19-r20.md, punto 2). Si una falla, se registra y se sigue con las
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

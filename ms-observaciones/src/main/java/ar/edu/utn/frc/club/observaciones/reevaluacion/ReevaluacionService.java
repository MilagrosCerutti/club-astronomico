package ar.edu.utn.frc.club.observaciones.reevaluacion;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Orquesta una pasada del proceso B (decisión 0017, punto 2). Sin @Transactional: cada reserva tiene su transacción
 * corta, en ReevaluadorReserva, o la de B si se reintenta su reasignación, y un error en una no corta las demás. Solo depende
 * de flechas del grafo del plan 1.
 */
@Service
public class ReevaluacionService {

    private static final Logger log = LoggerFactory.getLogger(ReevaluacionService.class);

    private final ReservaConsultas consultas;
    private final EquipamientoClient equipamiento;
    private final ReevaluadorReserva reevaluador;
    private final Clock reloj;
    private final ReasignacionService reasignacion;
    private final CierreService cierre;
    private final NochePublicaService noches;

    public ReevaluacionService(ReservaConsultas consultas, EquipamientoClient equipamiento,
                               ReevaluadorReserva reevaluador, Clock reloj, CierreService cierre,
                               ReasignacionService reasignacion, NochePublicaService noches) {
        this.consultas = consultas;
        this.equipamiento = equipamiento;
        this.reevaluador = reevaluador;
        this.reloj = reloj;
        this.reasignacion = reasignacion;
        this.cierre = cierre;
        this.noches = noches;
    }

    /**
     * Una pasada, con un solo ahora. Cada paso está protegido por separado (decisión 0017, punto 2): que falle uno, por
     * ejemplo porque no se puede leer la base o falta un bean, no impide los demás. Los equipos y las reservas futuras
     * son dos pasos: el mapa de operativos pasa del primero al segundo y, si no se pudieron listar los equipos, llega
     * vacío. Entonces ninguna CONFIRMADA ni CONDICIONAL se evalúa, porque sin el equipo no se conoce su umbral de viento
     * (punto 4), pero las REACOMODO_PENDIENTE se reintentan igual. Sin transacción: el cierre automático abre la suya
     * por cada reserva (decisión 0015, punto 11). R20 como red de seguridad va dentro de evaluarNochesProximas
     * (0028-noches-r19-r20.md, punto 1).
     */
    public void ejecutar() {
        Instant ahora = reloj.instant();
        // Variable local y no atributo: es de esta pasada. La lambda no la reasigna, solo la llena
        Map<Long, Equipo> operativos = new HashMap<>();
        paso("cancelar los reacomodos vencidos", () -> cancelarReacomodosVencidos(ahora));
        paso("revisar los equipos", () -> operativos.putAll(revisarEquipos(ahora)));
        paso("reevaluar las reservas futuras", () -> reevaluarReservasFuturas(ahora, operativos));
        paso("cerrar automáticamente", () -> cerrarAutomaticamente(ahora));
        paso("evaluar las noches próximas", noches::evaluarNochesProximas);
        paso("finalizar las noches terminadas", noches::finalizarNochesTerminadas);
    }

    /**
     * Proceso B, paso 6. El cierre es de B, y cerrarAutomaticamente no dice qué reservas cerró (A.6). Para que quede
     * una línea por cada una (criterio V7, documento 10, sección 4.4), se listan las que ya terminaron antes de llamarlo
     * y se releen después. Se lista con ahora y no con ahora - 24 h, así no se repite el parámetro de B
     * (reservas.cierre-automatico-horas): las que terminaron hace menos no cambian y no se registran. Si el registro
     * falla, el cierre corre igual: es solo para el log.
     */
    private void cerrarAutomaticamente(Instant ahora) {
        List<Long> terminadas = terminadasAntesDelCierre(ahora);
        cierre.cerrarAutomaticamente(ahora);
        registrarCerradas(terminadas);
    }

    private List<Long> terminadasAntesDelCierre(Instant ahora) {
        try {
            return consultas.pendientesDeCierre(ahora).stream().map(Reserva::getId).toList();
        } catch (RuntimeException e) {
            log.warn("No se pudieron listar las reservas terminadas: el cierre automático corre igual, sin una línea por reserva", e);
            return List.of();
        }
    }

    /** Solo las que quedaron FINALIZADA con el indicador: una que cerró el instructor en el medio no es automática. */
    private void registrarCerradas(List<Long> terminadas) {
        for (Long reservaId : terminadas) {
            try {
                consultas.buscarPorId(reservaId)
                        .filter(reserva -> reserva.getEstado() == EstadoReserva.FINALIZADA && reserva.isCierreAutomatico())
                        .ifPresent(reserva -> log.info("Reserva {} cerrada automáticamente, sin horas ni inasistencia",
                                reserva.getId()));
            } catch (RuntimeException e) {
                log.warn("No se pudo comprobar si la reserva {} se cerró automáticamente", reservaId, e);
            }
        }
    }

    private static void paso(String nombre, Runnable accion) {
        try {
            accion.run();
        } catch (RuntimeException e) {
            log.warn("No se pudo {} en esta reevaluación", nombre, e);
        }
    }

    /** Proceso B, paso 5. */
    private void cancelarReacomodosVencidos(Instant ahora) {
        for (Long reservaId : consultas.reacomodosEmpezados(ahora)) {
            try {
                reevaluador.cancelarReacomodoVencido(reservaId);
            } catch (OptimisticLockingFailureException e) {
                cambioMientrasSeProcesaba(reservaId);
            } catch (RuntimeException e) {
                log.warn("La reserva {} queda como estaba en esta reevaluación", reservaId, e);
            }
        }
    }

    /**
     * Proceso B, pasos 1 a 4. Corre después de revisar los equipos y recibe sus operativos: la reasignación cambia el
     * estado de las reservas, así que se listan recién ahora. Si la revisión falló, operativos llega vacío.
     */
    private void reevaluarReservasFuturas(Instant ahora, Map<Long, Equipo> operativos) {
        for (Long reservaId : consultas.futurasActivas(ahora)) {
            try {
                reevaluarUna(reservaId, operativos, ahora);
            } catch (OptimisticLockingFailureException e) {
                cambioMientrasSeProcesaba(reservaId);
            } catch (RuntimeException e) {
                log.warn("La reserva {} queda como estaba en esta reevaluación", reservaId, e);
            }
        }
    }

    /**
     * Otro pedido guardó la reserva mientras se procesaba, y @Version rechazó este guardado (decisión 0020, punto 5).
     * No es un error: queda como la dejó ese pedido, y la pasada siguiente la vuelve a leer. Por eso va con nivel info,
     * con el id y sin stack trace.
     */
    private static void cambioMientrasSeProcesaba(Long reservaId) {
        log.info("La reserva {} cambió mientras se reevaluaba: queda como la dejó el otro cambio y se revisa en la pasada siguiente",
                reservaId);
    }

    /**
     * Proceso B, paso 1: una reserva que sigue en REACOMODO_PENDIENTE se reintenta acá, fuera de toda transacción de D,
     * porque B abre la suya y relee la reserva para ver si cambió (decisión 0018, punto 6). Los pasos 2 a 4 no se le
     * aplican. Las demás siguen en ReevaluadorReserva, que la vuelve a leer en su transacción (decisión 0017, punto 1).
     */
    private void reevaluarUna(Long reservaId, Map<Long, Equipo> operativos, Instant ahora) {
        Optional<Reserva> leida = consultas.buscarPorId(reservaId);
        if (leida.isPresent() && leida.get().getEstado() == EstadoReserva.REACOMODO_PENDIENTE) {
            reasignacion.reintentar(leida.get());
        } else {
            reevaluador.reevaluar(reservaId, operativos, ahora);
        }
    }

    /**
     * Una consulta por equipo y por pasada. procesarEquipoNoOperativo va fuera de toda transacción de reserva, porque
     * el dominio §8 pide que cada reserva se reasigne en la suya. Si ms-equipamiento no responde, no se asume que el
     * equipo se rompió: dominio §8, "se sigue con el último estado conocido".
     * <p>
     * Las dos fallas se atrapan por separado porque dejan las reservas distintas (documento 12, sección 4). Si no se
     * pudo leer el equipo, no se tocó ninguna de sus reservas, y el WARN lo dice.
     */
    private Map<Long, Equipo> revisarEquipos(Instant ahora) {
        Map<Long, Equipo> operativos = new HashMap<>();
        for (Long equipoId : consultas.equiposConReservasFuturas(ahora)) {
            try {
                Equipo equipo = equipamiento.obtenerEquipo(equipoId);
                if (equipo.estado() == EstadoEquipo.OPERATIVO) {
                    operativos.put(equipoId, equipo);
                    continue;
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo revisar el equipo {}: sus reservas quedan como estaban en esta reevaluación", equipoId, e);
                continue;
            }
            reasignarReservasDe(equipoId);
        }
        return operativos;
    }

    /**
     * procesarEquipoNoOperativo puede lanzar por tres causas, y desde acá no se distinguen (dos son IllegalStateException):
     * <ul>
     *   <li>falló una reserva: las demás quedaron guardadas, cada una en su transacción, y la que falló sigue CONFIRMADA
     *       o CONDICIONAL (0027-reasignacion-concurrente.md);</li>
     *   <li>falló la consulta del equipo al final, antes de R20: las reservas ya se procesaron, y no se llamó a
     *       quitarEquipo (0029-evento-atrasado.md);</li>
     *   <li>falló quitarEquipo en alguna noche: las reservas ya se procesaron, y quitarEquipo siguió con las demás
     *       noches antes de lanzar, así que todas las que no fallaron ya cambiaron, antes o después de la que falló
     *       (0028-noches-r19-r20.md, punto 11).</li>
     * </ul>
     * El WARN dice lo que es cierto en las tres, y la causa queda en la excepción. procesarEquipoNoOperativo solo se
     * vuelve a llamar si al equipo le queda alguna reserva CONFIRMADA o CONDICIONAL, porque solo esas lo traen a la
     * revisión (equiposConReservasFuturas). Si no, las pendientes se reintentan en las reservas futuras, y R20 lo
     * aplica la revisión de equipos de evaluarNochesProximas, en esta pasada y en las siguientes.
     */
    private void reasignarReservasDe(Long equipoId) {
        try {
            reasignacion.procesarEquipoNoOperativo(equipoId);
        } catch (RuntimeException e) {
            log.warn("No se terminó de procesar el equipo {}: lo que ya se guardó queda así, y sus reservas activas y "
                    + "sus noches se vuelven a revisar en las pasadas siguientes", equipoId, e);
        }
    }
}

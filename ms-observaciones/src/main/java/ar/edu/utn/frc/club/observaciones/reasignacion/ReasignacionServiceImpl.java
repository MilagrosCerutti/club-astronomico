package ar.edu.utn.frc.club.observaciones.reasignacion;

import java.time.Clock;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import jakarta.persistence.EntityManager;

/**
 * Proceso C, paso 6, y R16. Primero consulta, sin transacción, y después aplica el resultado en una transacción por
 * reserva: si una falla, las demás quedan como quedaron (dominio §8, consistencia del proceso C; decisión 0018, punto 6).
 * Sin @Profile y sin fake, y sin @Lazy: todos sus beans existen con y sin ese perfil (punto 3). Corre solo desde el
 * aviso de eventos y desde la reevaluación, nunca dentro del pedido de una persona (punto 12).
 */
@Service
public class ReasignacionServiceImpl implements ReasignacionService {

    private static final Logger log = LoggerFactory.getLogger(ReasignacionServiceImpl.class);

    static final String AVISO_REASIGNADA = "Tu reserva se reasignó al equipo ";
    static final String AVISO_CANCELADA = "Tu reserva se canceló sin penalidad: no hay un equipo equivalente disponible";

    private final ReservaConsultas consultas;
    private final ReservaComandos comandos;
    private final SelectorEquivalente selector;
    private final EquipamientoClient equipamiento;
    private final AvisoService avisos;
    private final NochePublicaService noches;
    private final TransactionTemplate transaccion;
    private final EntityManager entityManager;
    private final Clock reloj;

    /** EntityManager: es de Spring, no de otra integrante, así que no suma flechas al grafo del plan 1 (decisión 0027). */
    ReasignacionServiceImpl(ReservaConsultas consultas, ReservaComandos comandos, SelectorEquivalente selector,
                            EquipamientoClient equipamiento, AvisoService avisos, NochePublicaService noches,
                            TransactionTemplate transaccion, EntityManager entityManager, Clock reloj) {
        this.consultas = consultas;
        this.comandos = comandos;
        this.selector = selector;
        this.equipamiento = equipamiento;
        this.avisos = avisos;
        this.noches = noches;
        this.transaccion = transaccion;
        this.entityManager = entityManager;
        this.reloj = reloj;
    }

    /**
     * Repetirlo es seguro: las ya reasignadas no están más en este equipo, y las canceladas no son activas (dominio §8).
     * Si algo falla, lo ya procesado queda guardado y la excepción sale, para que ms-equipamiento reintente (punto 9).
     * Un conflicto de versión no es una falla si la otra corrida ya resolvió la reserva (decisión 0027, punto 1).
     * R20 solo si el equipo sigue sin estar operativo: un evento atrasado no lo saca de sus noches (decisión 0029).
     */
    @Override
    public void procesarEquipoNoOperativo(Long equipoId) {
        boolean huboFallas = false;
        for (Reserva reserva : consultas.futurasActivasDeEquipo(equipoId)) {
            try {
                procesar(reserva);
            } catch (RuntimeException e) {
                if (e instanceof OptimisticLockingFailureException && laResolvioOtraCorrida(reserva.getId(), equipoId)) {
                    continue;
                }
                log.warn("No se pudo procesar la reserva {} del equipo {}", reserva.getId(), equipoId, e);
                huboFallas = true;
            }
        }
        if (sigueNoOperativo(equipoId)) {
            noches.quitarEquipo(equipoId);
        } else {
            log.info("El equipo {} volvió a estar operativo: no se quita de sus noches", equipoId);
        }
        if (huboFallas) {
            throw new IllegalStateException("No se pudieron procesar todas las reservas del equipo " + equipoId);
        }
    }

    /**
     * Decisión 0029. Se consulta recién ahora, después de las reservas, para tener el estado más actual. Si no se puede
     * saber, la excepción sale y el evento responde 5xx: quitar un equipo de una noche no tiene vuelta atrás, así que no
     * se hace sin el dato. Es al revés que en decidir, donde la reserva queda pendiente y eso sí se puede retomar.
     */
    private boolean sigueNoOperativo(Long equipoId) {
        return equipamiento.obtenerEquipo(equipoId).estado() != EstadoEquipo.OPERATIVO;
    }

    /** Si el turno ya empezó, no hace nada: esa cancelación es de la reevaluación (R16; punto 11). */
    @Override
    public void reintentar(Reserva reserva) {
        if (esFutura(reserva)) {
            procesar(reserva);
        }
    }

    private void procesar(Reserva reserva) {
        Decision decision = decidir(reserva);
        if (decision.accion() != Accion.NO_TOCAR) {
            transaccion.executeWithoutResult(estado -> aplicar(reserva, decision));
        }
    }

    /** Cualquier falla, incluido que falte un bean, es "no se sabe": nunca se reasigna ni se cancela sin verificar (punto 4). */
    private Decision decidir(Reserva reserva) {
        try {
            Equipo original = equipamiento.obtenerEquipo(reserva.getEquipoId());
            // Un evento atrasado no manda un aviso falso; las pendientes sí se reintentan (punto 7)
            if (original.estado() == EstadoEquipo.OPERATIVO && reserva.getEstado() != EstadoReserva.REACOMODO_PENDIENTE) {
                return new Decision(Accion.NO_TOCAR, null);
            }
            Optional<Equipo> equivalente = selector.elegir(reserva, original.tipo());
            return equivalente.map(equipo -> new Decision(Accion.REASIGNAR, equipo))
                    .orElseGet(() -> new Decision(Accion.CANCELAR, null));
        } catch (RuntimeException e) {
            log.warn("La reserva {} queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente", reserva.getId(), e);
            return new Decision(Accion.DEJAR_PENDIENTE, null);
        }
    }

    /**
     * Relee la reserva: pudo cambiar mientras se consultaba (punto 6). Una que ya está en REACOMODO_PENDIENTE no se
     * vuelve a pasar (decisión 0008, punto 9). Guarda y escribe antes de avisar: si otra corrida la cambió después de
     * la relectura, @Version la rechaza en el flush y no queda en el log un aviso que no se guardó. La entidad la sigue
     * JPA, así que el aviso se guarda en el mismo commit (decisión 0027, punto 2, que modifica la 0018, punto 8).
     */
    private void aplicar(Reserva leida, Decision decision) {
        Optional<Reserva> releida = consultas.buscarPorId(leida.getId()).filter(actual -> sigueIgual(leida, actual));
        if (releida.isEmpty()) {
            log.info("La reserva {} cambió mientras se buscaba un equivalente: queda como está", leida.getId());
            return;
        }
        Reserva reserva = releida.get();
        if (reserva.getEstado() != EstadoReserva.REACOMODO_PENDIENTE) {
            reserva.pasarAReacomodo();
        }
        String aviso = switch (decision.accion()) {
            case REASIGNAR -> {
                reserva.reasignar(decision.equivalente().id());
                yield AVISO_REASIGNADA + decision.equivalente().nombre();
            }
            case CANCELAR -> {
                reserva.cancelar(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
                yield AVISO_CANCELADA;
            }
            // Sin aviso: el proceso C avisa solo al reasignar o al cancelar (punto 8)
            case DEJAR_PENDIENTE, NO_TOCAR -> null;
        };
        comandos.guardar(reserva);
        escribirYa();
        if (aviso != null) {
            avisos.avisarSocio(reserva, aviso);
        }
    }

    /**
     * Sin el flush, el UPDATE con la versión sale recién en el commit. Lo traduce como lo haría el commit: el
     * EntityManager compartido lanza la excepción de JPA, y la reevaluación y procesarEquipoNoOperativo atrapan la de Spring.
     */
    private void escribirYa() {
        try {
            entityManager.flush();
        } catch (RuntimeException e) {
            DataAccessException traducida = EntityManagerFactoryUtils.convertJpaAccessExceptionIfPossible(e);
            throw traducida != null ? traducida : e;
        }
    }

    /**
     * Decisión 0027, punto 1: después de un conflicto de versión, la falla es real solo si la reserva todavía necesita
     * este evento, es decir, si sigue CONFIRMADA o CONDICIONAL, futura y en el equipo. En otro equipo, cancelada o
     * finalizada, en REACOMODO_PENDIENTE (la retoma la reevaluación, decisión 0018, punto 10), con el turno empezado o
     * borrada, ya la resolvió la otra corrida. Si no se puede releer, no se sabe, y es una falla.
     */
    private boolean laResolvioOtraCorrida(Long reservaId, Long equipoId) {
        Optional<Reserva> actual;
        try {
            actual = consultas.buscarPorId(reservaId);
        } catch (RuntimeException e) {
            log.warn("No se pudo releer la reserva {} después de un conflicto de versión", reservaId, e);
            return false;
        }
        if (actual.isEmpty()) {
            log.info("La reserva {} cambió en otra corrida y ya no existe: no es una falla", reservaId);
            return true;
        }
        Reserva reserva = actual.get();
        if (sigueSinResolver(reserva, equipoId)) {
            return false;
        }
        log.info("La reserva {} ya la resolvió otra corrida (estado {}, equipo {}): no es una falla",
                reservaId, reserva.getEstado(), reserva.getEquipoId());
        return true;
    }

    private boolean sigueSinResolver(Reserva reserva, Long equipoId) {
        return (reserva.getEstado() == EstadoReserva.CONFIRMADA || reserva.getEstado() == EstadoReserva.CONDICIONAL)
                && reserva.getEquipoId().equals(equipoId)
                && esFutura(reserva);
    }

    private boolean sigueIgual(Reserva leida, Reserva actual) {
        return actual.getEstado() == leida.getEstado()
                && actual.getEquipoId().equals(leida.getEquipoId())
                && actual.getFranja().equals(leida.getFranja())
                && esFutura(actual);
    }

    private boolean esFutura(Reserva reserva) {
        return reserva.getFranja().inicio().isAfter(reloj.instant());
    }

    private enum Accion {
        REASIGNAR, CANCELAR, DEJAR_PENDIENTE, NO_TOCAR
    }

    /** equivalente: solo con REASIGNAR. */
    private record Decision(Accion accion, Equipo equivalente) {
    }
}

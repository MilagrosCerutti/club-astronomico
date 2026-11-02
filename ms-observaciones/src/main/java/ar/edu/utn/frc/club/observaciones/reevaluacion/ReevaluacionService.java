package ar.edu.utn.frc.club.observaciones.reevaluacion;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Orquesta una pasada del proceso B (decisión 0015, punto 2). Sin @Transactional: cada reserva tiene la suya, en
 * ReevaluadorReserva, y un error en una no corta las demás. Solo depende de flechas del grafo del plan 1.
 */
@Service
public class ReevaluacionService {

    private static final Logger log = LoggerFactory.getLogger(ReevaluacionService.class);

    private final ReservaConsultas consultas;
    private final EquipamientoClient equipamiento;
    private final ReevaluadorReserva reevaluador;
    private final ReasignacionService reasignacion;

    public ReevaluacionService(ReservaConsultas consultas, EquipamientoClient equipamiento,
                               ReevaluadorReserva reevaluador,
                               // TODO: quitar @Lazy cuando B integre la real (decisión 0015, punto 11)
                               @Lazy ReasignacionService reasignacion) {
        this.consultas = consultas;
        this.equipamiento = equipamiento;
        this.reevaluador = reevaluador;
        this.reasignacion = reasignacion;
    }

    /** Proceso B, pasos 1 a 4. Primero los equipos: la reasignación cambia el estado de las reservas que se listan después. */
    public void reevaluarReservasFuturas(Instant ahora) {
        Map<Long, Equipo> operativos = revisarEquipos(ahora);
        for (Long reservaId : consultas.futurasActivas(ahora)) {
            try {
                reevaluador.reevaluar(reservaId, operativos, ahora);
            } catch (RuntimeException e) {
                log.warn("La reserva {} queda como estaba en esta reevaluación", reservaId, e);
            }
        }
    }

    /**
     * Una consulta por equipo y por pasada. procesarEquipoNoOperativo va fuera de toda transacción de reserva, porque
     * el dominio §8 pide que cada reserva se reasigne en la suya. Si ms-equipamiento no responde, no se asume que el
     * equipo se rompió: dominio §8, "se sigue con el último estado conocido".
     */
    private Map<Long, Equipo> revisarEquipos(Instant ahora) {
        Map<Long, Equipo> operativos = new HashMap<>();
        for (Long equipoId : consultas.equiposConReservasFuturas(ahora)) {
            try {
                Equipo equipo = equipamiento.obtenerEquipo(equipoId);
                if (equipo.estado() == EstadoEquipo.OPERATIVO) {
                    operativos.put(equipoId, equipo);
                } else {
                    reasignacion.procesarEquipoNoOperativo(equipoId);
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo revisar el equipo {}: sus reservas quedan como estaban en esta reevaluación", equipoId, e);
            }
        }
        return operativos;
    }
}

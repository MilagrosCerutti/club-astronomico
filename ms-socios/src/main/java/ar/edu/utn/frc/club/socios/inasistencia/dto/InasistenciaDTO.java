package ar.edu.utn.frc.club.socios.inasistencia.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.inasistencia.Inasistencia;
import ar.edu.utn.frc.club.socios.inasistencia.MotivoInasistencia;

/**
 * Una inasistencia en GET /api/socios/{id}/inasistencias (decisión 0023, punto 4). inasistenciasEnVentana es el número
 * con el que entró, el que guarda la inasistencia, no un conteo de ahora. suspensionId es la suspensión que generó, o
 * null si todavía cuenta para R4 (decisión 0012, punto 4).
 */
public record InasistenciaDTO(Long id, Long reservaId, Instant fecha, MotivoInasistencia motivo,
                              int inasistenciasEnVentana, Long suspensionId) {

    /** Se llama dentro de la transacción: la suspensión es LAZY y open-in-view está apagado. */
    public static InasistenciaDTO de(Inasistencia inasistencia) {
        return new InasistenciaDTO(inasistencia.getId(), inasistencia.getReservaId(), inasistencia.getFecha(),
                inasistencia.getMotivo(), inasistencia.getInasistenciasEnVentana(),
                inasistencia.estaConsumida() ? inasistencia.getSuspension().getId() : null);
    }
}

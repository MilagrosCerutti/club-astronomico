package ar.edu.utn.frc.club.observaciones.cliente.socios.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;

/** Cuerpo de POST /internal/socios/{sub}/inasistencias (Anexo A.3). fecha es el inicio del turno, en UTC. */
public record InasistenciaDTO(Long reservaId, Instant fecha, MotivoInasistencia motivo) {
}

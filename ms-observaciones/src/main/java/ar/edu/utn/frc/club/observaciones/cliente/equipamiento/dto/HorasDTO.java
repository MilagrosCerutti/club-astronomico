package ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto;

/** Cuerpo de POST /internal/equipos/{id}/horas (Anexo A.3). */
public record HorasDTO(Long reservaId, double horas) {
}

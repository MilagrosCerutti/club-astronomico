package ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto;

/** Cuerpo de POST /internal/equipos/{id}/danios (Anexo A.3). */
public record DanioDTO(Long reservaId, String reportadoPor, String descripcion) {
}

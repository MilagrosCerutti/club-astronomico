package ar.edu.utn.frc.club.equipamiento.danio.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.equipamiento.danio.RegistroDanio;

/** Un elemento de GET /api/equipos/{id}/danios (decisión 0003). reservaId null = reportado fuera de una sesión. */
public record RegistroDanioDTO(Long id, Long equipoId, Long reservaId, String reportadoPor, String descripcion,
                               Instant fecha) {

    public static RegistroDanioDTO desde(RegistroDanio danio) {
        return new RegistroDanioDTO(danio.getId(), danio.getEquipo().getId(), danio.getReservaId(),
                danio.getReportadoPor(), danio.getDescripcion(), danio.getFecha());
    }
}

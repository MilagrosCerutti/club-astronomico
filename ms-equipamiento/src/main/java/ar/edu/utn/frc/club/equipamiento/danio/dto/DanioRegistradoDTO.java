package ar.edu.utn.frc.club.equipamiento.danio.dto;

import ar.edu.utn.frc.club.equipamiento.danio.RegistroDanio;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

/** Respuesta de un daño reportado: { danioId, equipoId, estado } (Anexo A.3), en /api y en /internal. */
public record DanioRegistradoDTO(Long danioId, Long equipoId, EstadoEquipo estado) {

    public static DanioRegistradoDTO desde(RegistroDanio danio) {
        return new DanioRegistradoDTO(danio.getId(), danio.getEquipo().getId(), danio.getEquipo().getEstado());
    }
}

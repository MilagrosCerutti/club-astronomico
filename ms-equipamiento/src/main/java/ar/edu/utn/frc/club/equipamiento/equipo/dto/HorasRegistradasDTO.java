package ar.edu.utn.frc.club.equipamiento.equipo.dto;

import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;

/** Respuesta de las horas: { "equipoId": 3, "horasUso": 40.0, "estado": "EN_MANTENIMIENTO" } (Anexo A.3). */
public record HorasRegistradasDTO(Long equipoId, double horasUso, EstadoEquipo estado) {

    public static HorasRegistradasDTO desde(Equipo equipo) {
        return new HorasRegistradasDTO(equipo.getId(), equipo.getHorasUso(), equipo.getEstado());
    }
}

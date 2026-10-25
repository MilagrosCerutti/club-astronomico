package ar.edu.utn.frc.club.equipamiento.equipo.dto;

import ar.edu.utn.frc.club.equipamiento.equipo.Aptitud;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoHabilitacion;

/** Contrato del Anexo A.3: los mismos campos en /api/equipos y en /internal/equipos. */
public record EquipoDTO(Long id, String nombre, TipoEquipo tipo, EstadoEquipo estado, Aptitud aptitud,
                        TipoHabilitacion habilitacionRequerida, double umbralVientoKmh, double horasUso,
                        double horasMantenimiento) {

    public static EquipoDTO desde(Equipo equipo) {
        return new EquipoDTO(equipo.getId(), equipo.getNombre(), equipo.getTipo(), equipo.getEstado(),
                equipo.getAptitud(), equipo.getHabilitacionRequerida(), equipo.getUmbralVientoKmh(),
                equipo.getHorasUso(), equipo.getHorasMantenimiento());
    }
}

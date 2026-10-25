package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;

/**
 * Equipo tal como lo informa ms-equipamiento (Anexo A.6, dueña B): los mismos campos que EquipoDTO de A.3.
 * habilitacionRequerida usa TipoHabilitacion de cliente/socios (A), como dice la tabla de tipos de A.6.
 */
public record Equipo(Long id, String nombre, TipoEquipo tipo, EstadoEquipo estado, Aptitud aptitud,
                     TipoHabilitacion habilitacionRequerida, double umbralVientoKmh, double horasUso,
                     double horasMantenimiento) {
}

package ar.edu.utn.frc.club.equipamiento.equipo.dto;

import ar.edu.utn.frc.club.equipamiento.equipo.Aptitud;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoHabilitacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de POST y PUT /api/equipos (decisión 0003). Sin estado ni horasUso: cambian por
 * mantenimiento, reparación, horas y daños. Double y no double: si falta el campo, @NotNull lo
 * informa en vez de tomarlo como 0.
 */
public record EquipoPedido(
        @NotBlank(message = "es obligatorio") @Size(max = 120, message = "admite hasta 120 caracteres") String nombre,
        @NotNull(message = "es obligatorio") TipoEquipo tipo,
        @NotNull(message = "es obligatorio") Aptitud aptitud,
        @NotNull(message = "es obligatorio") TipoHabilitacion habilitacionRequerida,
        @NotNull(message = "es obligatorio") @Positive(message = "tiene que ser mayor que 0") Double umbralVientoKmh,
        @NotNull(message = "es obligatorio") @Positive(message = "tiene que ser mayor que 0") Double horasMantenimiento) {
}

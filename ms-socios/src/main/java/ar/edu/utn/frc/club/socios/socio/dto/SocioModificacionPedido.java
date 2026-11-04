package ar.edu.utn.frc.club.socios.socio.dto;

import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de PUT /api/socios/{id} (decisión 0022, punto 4): solo nombre y estado; la cuota y la categoría cambian por
 * sus PATCH. La baja es estado INACTIVO (A.5), y ACTIVO lo reactiva.
 */
public record SocioModificacionPedido(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 255, message = "El nombre tiene como máximo 255 caracteres") String nombre,
        @NotNull(message = "El estado es obligatorio") EstadoSocio estado) {
}

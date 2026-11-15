package ar.edu.utn.frc.club.socios.socio.dto;

import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de POST /api/socios (decisión 0023, punto 4): todos obligatorios. El id es el sub del usuario que el
 * administrador ya creó en Keycloak (0023, punto 3). El socio nace ACTIVO, así que el estado no viene.
 * - id: @NotNull y no @NotBlank, porque @IdSocio ya rechaza el texto vacío; así cada caso da un solo error. El
 *   @Schema es solo para Swagger: swagger-core no ve el @Pattern que está dentro de @IdSocio, y no valida nada.
 * - cuotaAlDia: Boolean y no boolean, para que si falta responda 400 en lugar de llegar como false.
 * - nombre: como máximo 255, el largo de la columna que crea Hibernate; si no, la base respondería 500.
 */
public record SocioAltaPedido(
        @NotNull(message = "El id es obligatorio") @IdSocio @Schema(pattern = IdSocio.PATRON) String id,
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 255, message = "El nombre tiene como máximo 255 caracteres") String nombre,
        @NotNull(message = "La categoría es obligatoria") CategoriaSocio categoria,
        @NotNull(message = "La cuota al día es obligatoria") Boolean cuotaAlDia) {
}

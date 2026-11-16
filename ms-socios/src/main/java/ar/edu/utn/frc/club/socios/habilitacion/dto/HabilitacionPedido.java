package ar.edu.utn.frc.club.socios.habilitacion.dto;

import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /api/habilitaciones (decisión 0023, punto 4). socioId: @NotNull y no @NotBlank, porque @IdSocio ya
 * rechaza el texto vacío; así cada caso da un solo error. El @Schema es solo para Swagger, como en SocioAltaPedido.
 * La fecha no viene: es el momento en que se otorga.
 */
public record HabilitacionPedido(
        @NotNull(message = "El socio es obligatorio") @IdSocio @Schema(pattern = IdSocio.PATRON) String socioId,
        @NotNull(message = "El tipo es obligatorio") TipoHabilitacion tipo) {
}

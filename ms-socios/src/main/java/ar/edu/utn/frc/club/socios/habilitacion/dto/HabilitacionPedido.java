package ar.edu.utn.frc.club.socios.habilitacion.dto;

import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /api/habilitaciones (decisión 0023, punto 4). socioId: @NotNull y no @NotBlank, porque @IdSocio ya
 * rechaza el texto vacío; así cada caso da un solo error. La fecha no viene: es el momento en que se otorga.
 */
public record HabilitacionPedido(
        @NotNull(message = "El socio es obligatorio") @IdSocio String socioId,
        @NotNull(message = "El tipo es obligatorio") TipoHabilitacion tipo) {
}

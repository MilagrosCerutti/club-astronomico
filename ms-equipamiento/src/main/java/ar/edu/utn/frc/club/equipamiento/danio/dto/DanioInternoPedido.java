package ar.edu.utn.frc.club.equipamiento.danio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /internal/equipos/{id}/danios, el daño informado en un cierre (Anexo A.3). Acá reportadoPor sí
 * viene en el cuerpo: el token es el de servicio, no el de quien cerró la sesión.
 */
public record DanioInternoPedido(
        @NotNull(message = "es obligatorio") Long reservaId,
        @NotBlank(message = "es obligatorio") String reportadoPor,
        @NotBlank(message = "es obligatoria") @Size(max = 1000, message = "admite hasta 1000 caracteres")
        String descripcion) {
}

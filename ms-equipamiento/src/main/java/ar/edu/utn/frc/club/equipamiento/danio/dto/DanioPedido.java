package ar.edu.utn.frc.club.equipamiento.danio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * POST /api/equipos/{id}/danios (Anexo A.3): solo la descripción. reportadoPor sale del token,
 * nunca del cuerpo; si el cuerpo lo trae, se ignora.
 */
public record DanioPedido(
        @NotBlank(message = "es obligatoria") @Size(max = 1000, message = "admite hasta 1000 caracteres")
        String descripcion) {
}

package ar.edu.utn.frc.club.socios.socio.dto;

import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import jakarta.validation.constraints.NotNull;

/** Cuerpo de PATCH /api/socios/{id}/categoria (decisión 0023, punto 4). */
public record CategoriaPedido(@NotNull(message = "La categoría es obligatoria") CategoriaSocio categoria) {
}

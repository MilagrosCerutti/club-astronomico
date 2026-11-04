package ar.edu.utn.frc.club.socios.socio.dto;

import jakarta.validation.constraints.NotNull;

/** Cuerpo de PATCH /api/socios/{id}/cuota (decisión 0022, punto 4). Boolean, para que si falta responda 400. */
public record CuotaPedido(@NotNull(message = "La cuota al día es obligatoria") Boolean cuotaAlDia) {
}

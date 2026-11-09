package ar.edu.utn.frc.club.observaciones.noche.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /api/noches (Anexo A.5). equipos sin venir es 400; equipos vacío es 422, porque el pedido está bien
 * formado y lo que no se cumple es R18 (decisión 0024, punto 3).
 */
public record NochePedido(
        @NotNull(message = "El inicio es obligatorio") Instant inicio,
        @NotNull(message = "El fin es obligatorio") Instant fin,
        @NotNull(message = "Los equipos son obligatorios")
        List<@NotNull(message = "El equipo es obligatorio") @Valid EquipoNochePedido> equipos) {
}

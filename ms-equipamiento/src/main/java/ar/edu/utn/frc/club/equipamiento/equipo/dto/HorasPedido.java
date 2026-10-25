package ar.edu.utn.frc.club.equipamiento.equipo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** POST /internal/equipos/{id}/horas: { "reservaId": 42, "horas": 2.5 } (Anexo A.3). */
public record HorasPedido(
        @NotNull(message = "es obligatorio") Long reservaId,
        @NotNull(message = "es obligatorio") @Positive(message = "tiene que ser mayor que 0") Double horas) {
}

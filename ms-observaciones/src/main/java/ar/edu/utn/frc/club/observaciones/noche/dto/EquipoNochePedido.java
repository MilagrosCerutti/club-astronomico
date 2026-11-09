package ar.edu.utn.frc.club.observaciones.noche.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Un equipo del cuerpo de POST /api/noches. El sub y el nombre no se validan contra Keycloak (dominio §4). */
public record EquipoNochePedido(
        @NotNull(message = "El equipo es obligatorio") Long equipoId,
        @NotBlank(message = "El instructor es obligatorio") @Size(max = 255) String instructorSub,
        @NotBlank(message = "El nombre del instructor es obligatorio") @Size(max = 255) String instructorNombre) {
}

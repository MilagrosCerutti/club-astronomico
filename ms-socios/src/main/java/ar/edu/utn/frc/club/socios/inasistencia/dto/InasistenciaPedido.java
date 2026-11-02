package ar.edu.utn.frc.club.socios.inasistencia.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.inasistencia.MotivoInasistencia;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Cuerpo de POST /internal/socios/{sub}/inasistencias (Anexo A.3). Las validaciones son las del contrato de socios;
 * los mensajes, los de sus ejemplos de error. fecha es el inicio del turno (R4) y no tiene límite de rango.
 */
public record InasistenciaPedido(
        @NotNull(message = "El id de la reserva es obligatorio")
        @Positive(message = "El id de la reserva tiene que ser positivo") Long reservaId,
        @NotNull(message = "La fecha es obligatoria") Instant fecha,
        @NotNull(message = "El motivo es obligatorio") MotivoInasistencia motivo) {
}

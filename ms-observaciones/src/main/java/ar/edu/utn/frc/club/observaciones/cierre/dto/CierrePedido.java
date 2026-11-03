package ar.edu.utn.frc.club.observaciones.cierre.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /api/reservas/{id}/cierre (Anexo A.5). asistio es Boolean para que un cuerpo sin el campo sea 400, y
 * no false. El tope de horasUso lo controla CierreSesionService, porque necesita la reserva (decisión 0015, punto 8).
 */
public record CierrePedido(
        @NotNull(message = "La asistencia es obligatoria") Boolean asistio,
        Double horasUso,
        @Valid DanioPedido danio) {

    /** Un @Positive en el campo rechazaría también un valor inválido con asistio false, y A.5 dice que ahí se ignora. */
    @JsonIgnore
    @AssertTrue(message = "Si el socio asistió, las horas de uso son obligatorias y mayores que 0")
    public boolean isHorasUsoValidas() {
        if (!Boolean.TRUE.equals(asistio)) {
            return true; // Sin asistencia, @NotNull informa el campo; con false, las horas se ignoran.
        }
        return horasUso != null && horasUso > 0;
    }
}

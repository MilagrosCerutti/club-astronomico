package ar.edu.utn.frc.club.observaciones.reserva.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST y PUT /api/reservas (Anexo A.5). sitioId es opcional: por defecto, reservas.sitio-por-defecto.
 * No tiene socioId: el socio es siempre el sub del JWT, y si el cuerpo lo trae se ignora.
 */
public record ReservaPedido(
        @NotNull(message = "El equipo es obligatorio") Long equipoId,
        @NotNull(message = "El objeto es obligatorio") Long objetoId,
        Long sitioId,
        @NotNull(message = "El inicio es obligatorio") Instant inicio,
        @NotNull(message = "El fin es obligatorio") Instant fin) {

    /** HorizonsAdapter exige minutos exactos: sin este control, un inicio con segundos daría 500 (decisión 0013, punto 4). */
    @JsonIgnore
    @AssertTrue(message = "El inicio y el fin tienen que estar en un minuto exacto")
    public boolean isInstantesEnMinutoExacto() {
        if (inicio == null || fin == null) {
            return true; // @NotNull informa el campo.
        }
        return enMinutoExacto(inicio) && enMinutoExacto(fin);
    }

    private static boolean enMinutoExacto(Instant instante) {
        return instante.getEpochSecond() % 60 == 0 && instante.getNano() == 0;
    }
}

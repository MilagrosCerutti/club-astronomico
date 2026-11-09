package ar.edu.utn.frc.club.socios.suspension.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /api/socios/{id}/suspensiones (decisión 0023, punto 4): los dos obligatorios y desde anterior a hasta.
 * Una suspensión que ya terminó se acepta: queda como registro y nunca está vigente.
 */
public record SuspensionPedido(
        @NotNull(message = "El desde es obligatorio") Instant desde,
        @NotNull(message = "El hasta es obligatorio") Instant hasta) {

    /**
     * Se valida con el cuerpo, antes del @PreAuthorize, así el 400 sale antes que el 403 (decisión 0023, punto 9) y
     * nombra el campo "desdeAnteriorAHasta" en errores. No copia la regla: le pregunta a FranjaHoraria (commons), que
     * solo valida en su constructor. Con desde o hasta en null devuelve true, para que el error salga una sola vez,
     * por el @NotNull. @JsonIgnore: Jackson y Swagger no lo toman como un campo del cuerpo; Bean Validation lo valida
     * igual, porque es un getter (isX que devuelve boolean).
     */
    @JsonIgnore
    @AssertTrue(message = "El desde tiene que ser anterior al hasta")
    public boolean isDesdeAnteriorAHasta() {
        if (desde == null || hasta == null) {
            return true;
        }
        try {
            new FranjaHoraria(desde, hasta);
            return true;
        } catch (FranjaHorariaInvalidaException invalida) {
            return false;
        }
    }
}

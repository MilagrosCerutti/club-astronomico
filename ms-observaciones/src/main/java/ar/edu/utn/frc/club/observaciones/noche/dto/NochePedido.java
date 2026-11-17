package ar.edu.utn.frc.club.observaciones.noche.dto;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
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

    /**
     * Franja semiabierta (plan 2.1): el inicio tiene que ser anterior al fin (decisión 0030, que modifica la 0024,
     * punto 5). Le pregunta a FranjaHoraria en lugar de copiar la regla, como ReservaPedido y SuspensionPedido de
     * ms-socios. Así el 400 nombra un campo y sale al validar el cuerpo, antes que el 403. Con inicio o fin en null
     * devuelve true, para que el error salga una sola vez, por el @NotNull. @JsonIgnore: Jackson y Swagger no lo toman
     * como un campo del cuerpo. FranjaHoraria sigue en NocheService como segunda defensa.
     */
    @JsonIgnore
    @AssertTrue(message = "El inicio tiene que ser anterior al fin")
    public boolean isInicioAnteriorAlFin() {
        if (inicio == null || fin == null) {
            return true; // @NotNull informa el campo.
        }
        try {
            new FranjaHoraria(inicio, fin);
            return true;
        } catch (FranjaHorariaInvalidaException invalida) {
            return false;
        }
    }
}

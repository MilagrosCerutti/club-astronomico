package ar.edu.utn.frc.club.observaciones.reserva.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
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

    /**
     * Franja semiabierta (plan 2.1): el inicio tiene que ser anterior al fin. Le pregunta a FranjaHoraria en lugar de
     * copiar la regla, como SuspensionPedido de ms-socios. Así el 400 nombra un campo y sale al validar el cuerpo,
     * antes que el 403 o el 404. FranjaHoraria sigue en ReservaService como segunda defensa (documento 17 de D).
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

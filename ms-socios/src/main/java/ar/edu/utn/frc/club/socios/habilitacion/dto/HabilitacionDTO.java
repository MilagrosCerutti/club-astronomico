package ar.edu.utn.frc.club.socios.habilitacion.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.habilitacion.Habilitacion;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;

/** Una habilitación en GET /api/socios/{id}/habilitaciones (decisión 0023, punto 4). fecha es cuándo se otorgó. */
public record HabilitacionDTO(Long id, String socioId, TipoHabilitacion tipo, Instant fecha) {

    /** Se llama dentro de la transacción: el socio es LAZY y open-in-view está apagado. */
    public static HabilitacionDTO de(Habilitacion habilitacion) {
        return new HabilitacionDTO(habilitacion.getId(), habilitacion.getSocio().getId(), habilitacion.getTipo(),
                habilitacion.getFecha());
    }
}

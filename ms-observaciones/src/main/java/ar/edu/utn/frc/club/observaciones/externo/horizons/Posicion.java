package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Instant;
import java.util.Objects;

/** Dato del dominio: no expone el JSON ni las columnas de Horizons. */
public record Posicion(Instant instante, double elevacionGrados, double azimutGrados,
                       double iluminacionPorcentaje) {
    public Posicion {
        Objects.requireNonNull(instante, "instante");
        if (!Double.isFinite(elevacionGrados) || !Double.isFinite(azimutGrados)
                || !Double.isFinite(iluminacionPorcentaje)) {
            throw new IllegalArgumentException("La posición debe tener valores finitos");
        }
    }
}

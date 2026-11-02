package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import java.time.Instant;
import java.util.Objects;

/** Valores horarios en las unidades que usa R11: porcentaje y kilómetros por hora. */
public record MuestraClima(Instant instante, double nubosidadPorcentaje, double vientoKmh,
                           double humedadPorcentaje) {
    public MuestraClima {
        Objects.requireNonNull(instante, "instante");
        if (!Double.isFinite(nubosidadPorcentaje) || nubosidadPorcentaje < 0 || nubosidadPorcentaje > 100
                || !Double.isFinite(vientoKmh) || vientoKmh < 0
                || !Double.isFinite(humedadPorcentaje) || humedadPorcentaje < 0 || humedadPorcentaje > 100) {
            throw new IllegalArgumentException("La muestra meteorológica contiene valores inválidos");
        }
    }
}
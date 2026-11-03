package ar.edu.utn.frc.club.observaciones.externo.astro;

import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Component;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;

/** Convierte ascensión recta y declinación del catálogo en elevación topocéntrica aproximada. */
@Component
public class CalculadoraCoordenadas {
    private static final double SEGUNDOS_DIA = 86_400.0;
    private static final double JULIAN_UNIX_EPOCH = 2_440_587.5;

    public double elevacionGrados(double ascensionRectaGrados, double declinacionGrados,
                                  CoordenadasSitio sitio, Instant instante) {
        Objects.requireNonNull(sitio, "sitio");
        Objects.requireNonNull(instante, "instante");
        if (!Double.isFinite(ascensionRectaGrados) || ascensionRectaGrados < 0 || ascensionRectaGrados >= 360
                || !Double.isFinite(declinacionGrados) || declinacionGrados < -90 || declinacionGrados > 90) {
            throw new IllegalArgumentException("Coordenadas ecuatoriales inválidas");
        }

        double julian = JULIAN_UNIX_EPOCH + instante.getEpochSecond() / SEGUNDOS_DIA
                + instante.getNano() / (SEGUNDOS_DIA * 1_000_000_000.0);
        double siglos = (julian - 2_451_545.0) / 36_525.0;
        double gmst = 280.46061837 + 360.98564736629 * (julian - 2_451_545.0)
                + 0.000387933 * siglos * siglos - siglos * siglos * siglos / 38_710_000.0;
        double horaLocal = normalizar360(gmst + sitio.longitud()) - ascensionRectaGrados;
        double phi = Math.toRadians(sitio.latitud());
        double delta = Math.toRadians(declinacionGrados);
        double hora = Math.toRadians(normalizar180(horaLocal));
        double senoElevacion = Math.sin(phi) * Math.sin(delta)
                + Math.cos(phi) * Math.cos(delta) * Math.cos(hora);
        return Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, senoElevacion))));
    }

    private static double normalizar360(double grados) {
        return ((grados % 360.0) + 360.0) % 360.0;
    }

    private static double normalizar180(double grados) {
        return ((grados + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
    }
}
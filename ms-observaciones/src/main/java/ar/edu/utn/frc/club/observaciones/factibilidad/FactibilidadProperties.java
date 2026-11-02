package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Umbrales de R8-R11 y políticas del proveedor (claves exactas del plan A.7, dueña C). */
@ConfigurationProperties("factibilidad")
public record FactibilidadProperties(double elevacionMinimaGrados, Sol sol, Luna luna,
                                     Clima clima, int muestreoMinutos, Cache cache,
                                     int pronosticoAlcanceDias) {
    public record Sol(double maxCieloProfundo, double maxBrillante) { }
    public record Luna(double maxIluminacion, double elevacionHorizonteGrados) { }
    public record Clima(double maxNubosidad, double humedadAdvertencia) { }
    public record Cache(long pronosticoMinutos) { }
}

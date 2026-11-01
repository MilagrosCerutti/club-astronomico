package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Umbrales de R8–R11 y política de muestreo/caché (plan A.7, dueña C). */
@ConfigurationProperties("factibilidad")
public record FactibilidadProperties(double elevacionMinimaGrados, Sol sol, Luna luna,
                                     Clima clima, int muestreoMinutos, Cache cache) {
    public record Sol(double maxCieloProfundoGrados, double maxBrillanteGrados) { }
    public record Luna(double maxIluminacionPorcentaje, double elevacionHorizonteGrados) { }
    public record Clima(double maxNubosidadPorcentaje, double humedadAdvertenciaPorcentaje,
                        int pronosticoAlcanceDias) { }
    public record Cache(long pronosticoMinutos) { }
}
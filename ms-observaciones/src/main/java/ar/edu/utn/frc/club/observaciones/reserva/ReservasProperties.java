package ar.edu.utn.frc.club.observaciones.reserva;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parámetros de reservas.yml que usa el proceso A (Anexo A.7). @ConfigurationPropertiesScan lo registra solo
 * (decisión 0005, punto 8). Las demás claves de reservas.* las suman las tareas que las usan.
 */
@ConfigurationProperties("reservas")
public record ReservasProperties(Anticipacion anticipacion, Turno turno, Long sitioPorDefecto) {

    public record Anticipacion(int minHoras, int maxDias) {
    }

    public record Turno(int minMinutos, int maxHoras, int multiploMinutos) {
    }
}

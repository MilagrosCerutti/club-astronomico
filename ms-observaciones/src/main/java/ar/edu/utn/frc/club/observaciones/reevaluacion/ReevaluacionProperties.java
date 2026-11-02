package ar.edu.utn.frc.club.observaciones.reevaluacion;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parámetro de reservas.yml que usa R14 (Anexo A.7). @ConfigurationPropertiesScan lo registra solo (decisión 0005,
 * punto 8). reevaluacion.cron no está acá: lo lee directamente el @Scheduled de la tarea.
 */
@ConfigurationProperties("reevaluacion")
public record ReevaluacionProperties(int cancelacionClimaHoras) {
}

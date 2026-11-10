package ar.edu.utn.frc.club.observaciones.reevaluacion;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/**
 * Parámetro de reservas.yml que usa R14 (Anexo A.7). @ConfigurationPropertiesScan lo registra solo (decisión 0005,
 * punto 8). reevaluacion.cron no está acá: lo lee directamente el @Scheduled de la tarea.
 * <p>
 * Con @Validated, sin la clave el servicio no arranca (documento 12, sección 4). Es Integer y no int: un int sin su
 * clave valdría 0, y R14 dejaría de cancelar por clima.
 */
@Validated
@ConfigurationProperties("reevaluacion")
public record ReevaluacionProperties(@NotNull Integer cancelacionClimaHoras) {
}

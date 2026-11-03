package ar.edu.utn.frc.club.socios.suspension;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/**
 * Duración de la suspensión automática de R4 (Anexo A.7: socios.suspension.dias, en application.yml).
 * @DurationUnit(DAYS) lee el 30 del yml como una Duration de 30 × 24 h, como pide la decisión 0012 (punto 3).
 * Si falta la clave o vale 0, la aplicación no arranca.
 */
@Validated
@ConfigurationProperties("socios.suspension")
public record SuspensionProperties(@NotNull @DurationMin(days = 1) @DurationUnit(ChronoUnit.DAYS) Duration dias) {
}

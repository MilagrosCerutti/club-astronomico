package ar.edu.utn.frc.club.socios.inasistencia;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Parámetros de R4 (Anexo A.7: socios.inasistencias.ventana-dias y .limite, en application.yml).
 * @DurationUnit(DAYS) lee el 90 del yml como una Duration de 90 × 24 h sobre los Instant, como pide la decisión 0012
 * (punto 1). Si falta una clave o vale 0, la aplicación no arranca, en lugar de aplicar R4 con una ventana o un
 * límite que no sirven.
 */
@Validated
@ConfigurationProperties("socios.inasistencias")
public record InasistenciasProperties(
        @NotNull @DurationMin(days = 1) @DurationUnit(ChronoUnit.DAYS) Duration ventanaDias,
        @Positive int limite) {
}

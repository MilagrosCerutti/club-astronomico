package ar.edu.utn.frc.club.observaciones.reserva;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Parámetros de reservas.yml que usan el proceso A y R15 (Anexo A.7). @ConfigurationPropertiesScan lo registra solo
 * (decisión 0005, punto 8). Las demás claves de reservas.* las suman las tareas que las usan.
 * <p>
 * Con @Validated, si falta una clave el servicio no arranca (documento 12, sección 4; mismo criterio que
 * SitioNochesProperties, 0028-noches-r19-r20.md, punto 12). Los números son Integer y no int: un int sin su clave
 * vale 0 y @NotNull no tendría nada que rechazar. @Valid hace que se validen los campos de los records anidados, y
 * su @NotNull cubre que falte el bloque entero.
 */
@Validated
@ConfigurationProperties("reservas")
public record ReservasProperties(@NotNull @Valid Anticipacion anticipacion, @NotNull @Valid Turno turno,
                                 @NotNull Long sitioPorDefecto, @NotNull Integer cancelacionTardiaHoras) {

    public record Anticipacion(@NotNull Integer minHoras, @NotNull Integer maxDias) {
    }

    public record Turno(@NotNull Integer minMinutos, @NotNull Integer maxHoras, @NotNull Integer multiploMinutos) {
    }
}

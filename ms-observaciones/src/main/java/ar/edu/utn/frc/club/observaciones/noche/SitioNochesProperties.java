package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/**
 * El sitio de reservas.yml desde el que se evalúan las noches (Anexo A.5, A.7 y C.7). Es propio porque ReservasProperties
 * es de D y no es una flecha del grafo (0015-cierre-sesion.md, punto 10, y 0028-noches-r19-r20.md, punto 12): los dos
 * records conviven sobre el mismo prefijo. @ConfigurationPropertiesScan lo registra solo, y sin la clave no arranca.
 */
@Validated
@ConfigurationProperties("reservas")
public record SitioNochesProperties(@NotNull Long sitioPorDefecto) {
}

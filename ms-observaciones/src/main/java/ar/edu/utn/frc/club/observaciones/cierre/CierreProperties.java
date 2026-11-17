package ar.edu.utn.frc.club.observaciones.cierre;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/**
 * El parámetro de reservas.yml que define las dos caras de R15 (Anexo A.7): hasta cuándo se cierra a mano y desde
 * cuándo se cierra solo. Es propia porque ReservasProperties es de D y no es una flecha del grafo (decisión 0015,
 * punto 10). @ConfigurationPropertiesScan la registra sola, y las dos clases conviven sobre el mismo prefijo.
 * <p>
 * Con @Validated, si falta la clave el servicio no arranca, igual que ReservasProperties (documento 09 de B, 17.6).
 * Integer y no int: un int sin su clave vale 0, y entonces @NotNull no tendría nada que rechazar.
 */
@Validated
@ConfigurationProperties("reservas")
public record CierreProperties(@NotNull Integer cierreAutomaticoHoras) {
}

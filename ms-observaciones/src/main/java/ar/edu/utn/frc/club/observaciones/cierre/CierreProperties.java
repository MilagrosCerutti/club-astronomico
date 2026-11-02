package ar.edu.utn.frc.club.observaciones.cierre;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * El parámetro de reservas.yml que define las dos caras de R15 (Anexo A.7): hasta cuándo se cierra a mano y desde
 * cuándo se cierra solo. Es propia porque ReservasProperties es de D y no es una flecha del grafo (decisión 0015,
 * punto 10). @ConfigurationPropertiesScan la registra sola, y las dos clases conviven sobre el mismo prefijo.
 */
@ConfigurationProperties("reservas")
public record CierreProperties(int cierreAutomaticoHoras) {
}

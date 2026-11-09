package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Parámetros de noches.yml (Anexo A.7). @ConfigurationPropertiesScan lo registra solo (decisión 0005, punto 8). */
@ConfigurationProperties("noches")
public record NochesProperties(int anticipacionMinHoras, int visitantesPorEquipo, int evaluacionClimaHoras) {
}

package ar.edu.utn.frc.club.socios.elegibilidad.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;

/**
 * Respuesta de GET /internal/socios/{sub}/elegibilidad (Anexo A.3), con los campos en el orden del contrato.
 * suspendidoHasta es null si no hay suspensión vigente. ms-observaciones deduce R1
 * (activo && cuotaAlDia && suspendidoHasta == null), R3 (habilitado) y el cupo de R2.
 */
public record ElegibilidadDTO(
        String socioId,
        boolean activo,
        boolean cuotaAlDia,
        Instant suspendidoHasta,
        boolean habilitado,
        CategoriaSocio categoria,
        int cupoSemanal) {
}

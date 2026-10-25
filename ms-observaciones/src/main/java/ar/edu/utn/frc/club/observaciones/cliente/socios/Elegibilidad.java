package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;

/**
 * Elegibilidad de un socio (Anexo A.6, dueña A): los mismos campos que ElegibilidadDTO de A.3.
 * suspendidoHasta es null si no hay suspensión vigente. R1 = activo && cuotaAlDia && suspendidoHasta == null;
 * R3 = habilitado; R2 usa cupoSemanal.
 */
public record Elegibilidad(String socioId, boolean activo, boolean cuotaAlDia, Instant suspendidoHasta,
                           boolean habilitado, CategoriaSocio categoria, int cupoSemanal) {
}

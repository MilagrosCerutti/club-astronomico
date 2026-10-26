package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;

/**
 * Cliente de ms-socios (Anexo A.6, dueña A). Contrato creado por D en la Fase 1 (plan 2.5).
 * Lanza ServicioNoDisponibleException (503) si ms-socios no responde; cada llamadora decide qué hacer
 * según la sección 8 del dominio.
 */
public interface SociosClient {

    Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion);

    void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo);
}

package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;

/**
 * Cliente de ms-socios (Anexo A.6, dueña A). Contrato creado por D en la Fase 1 (plan 2.5).
 * Lanza ServicioNoDisponibleException (503) si ms-socios no responde; cada llamadora decide qué hacer
 * según la sección 8 del dominio.
 */
public interface SociosClient {

    /** @throws SocioNoEncontradoException si ms-socios responde 404 para ese sub (decisión 0013, punto 5) */
    Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion);

    /** @throws SocioNoEncontradoException si ms-socios responde 404 para ese sub (decisión 0014, punto 5) */
    void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo);
}

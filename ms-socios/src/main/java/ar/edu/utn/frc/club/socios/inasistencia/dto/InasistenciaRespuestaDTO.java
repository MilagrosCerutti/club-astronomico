package ar.edu.utn.frc.club.socios.inasistencia.dto;

import java.time.Instant;

/**
 * Respuesta de POST /internal/socios/{sub}/inasistencias (Anexo A.3), con los campos en el orden del contrato.
 * Es informativa: SociosClient.registrarInasistencia devuelve void.
 */
public record InasistenciaRespuestaDTO(int inasistenciasEnVentana, boolean suspendido, Instant suspendidoHasta) {

    /** suspendido sale de suspendidoHasta, así los dos campos no pueden contradecirse. */
    public static InasistenciaRespuestaDTO de(int inasistenciasEnVentana, Instant suspendidoHasta) {
        return new InasistenciaRespuestaDTO(inasistenciasEnVentana, suspendidoHasta != null, suspendidoHasta);
    }
}

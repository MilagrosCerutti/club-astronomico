package ar.edu.utn.frc.club.observaciones.noche.dto;

import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.noche.EstadoInscripcion;
import ar.edu.utn.frc.club.observaciones.noche.Inscripcion;

/** Respuesta de las inscripciones (Anexo A.5). Aviso ya es exactamente el objeto { mensaje, fecha } del contrato. */
public record InscripcionDTO(Long id, Long nocheId, String visitanteSub, EstadoInscripcion estado, int orden,
                             Aviso ultimoAviso) {

    public static InscripcionDTO desde(Inscripcion inscripcion) {
        return new InscripcionDTO(inscripcion.getId(), inscripcion.getNocheId(), inscripcion.getVisitanteSub(),
                inscripcion.getEstado(), inscripcion.getOrden(), inscripcion.getUltimoAviso());
    }
}

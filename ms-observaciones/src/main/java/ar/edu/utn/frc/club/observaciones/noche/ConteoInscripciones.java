package ar.edu.utn.frc.club.observaciones.noche;

/** Cuántas inscripciones hay de una noche en un estado. Es una fila de InscripcionRepository.contarPorNocheYEstado. */
public record ConteoInscripciones(Long nocheId, EstadoInscripcion estado, Long cantidad) {
}

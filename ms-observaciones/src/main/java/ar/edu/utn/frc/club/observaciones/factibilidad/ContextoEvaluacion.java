package ar.edu.utn.frc.club.observaciones.factibilidad;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/** Qué se evalúa (Anexo A.6, dueña C). objetoId es null en R19 (noches públicas: solo clima). */
public record ContextoEvaluacion(Long objetoId, Long sitioId, FranjaHoraria franja, double umbralVientoKmh) {
}

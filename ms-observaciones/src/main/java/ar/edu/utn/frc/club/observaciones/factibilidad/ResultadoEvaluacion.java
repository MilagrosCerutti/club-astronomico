package ar.edu.utn.frc.club.observaciones.factibilidad;

import java.time.Instant;
import java.util.List;

/**
 * Resultado de una evaluación (Anexo A.6, dueña C). regla y codigo son los de A.4 ("R8", "R8_ALTURA_MINIMA"),
 * o null si no hay rechazo. cieloVerificado y climaVerificado dicen qué parte se pudo evaluar.
 */
public record ResultadoEvaluacion(Veredicto veredicto, String regla, String codigo, String motivo,
                                  List<Advertencia> advertencias, boolean cieloVerificado,
                                  boolean climaVerificado, Instant evaluadoEn) {
}

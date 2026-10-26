package ar.edu.utn.frc.club.observaciones.factibilidad;

/**
 * Factibilidad del cielo y del clima (Anexo A.6, dueña C). Contrato creado por D en la Fase 1 (plan 2.5).
 */
public interface EvaluadorFactibilidad {

    /** Cielo + clima. */
    ResultadoEvaluacion evaluar(ContextoEvaluacion contexto);

    /** R8–R10. */
    ResultadoEvaluacion evaluarCielo(ContextoEvaluacion contexto);

    /** R11 (usado por R19). */
    ResultadoEvaluacion evaluarClima(ContextoEvaluacion contexto);
}

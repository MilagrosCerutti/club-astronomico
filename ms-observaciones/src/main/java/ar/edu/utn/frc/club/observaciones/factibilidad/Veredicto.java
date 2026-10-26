package ar.edu.utn.frc.club.observaciones.factibilidad;

/**
 * Veredicto de la evaluación (Anexo A.2, dueña C). Precedencia (A.6):
 * NO_FACTIBLE > CIELO_SIN_VERIFICAR > CLIMA_SIN_VERIFICAR > CLIMA_FUERA_DE_ALCANCE > FACTIBLE.
 */
public enum Veredicto {
    FACTIBLE,
    NO_FACTIBLE,
    CLIMA_FUERA_DE_ALCANCE,
    CLIMA_SIN_VERIFICAR,
    CIELO_SIN_VERIFICAR
}

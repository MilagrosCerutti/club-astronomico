package ar.edu.utn.frc.club.socios.inasistencia;

/**
 * Anexo A.2. NO_ASISTIO lo manda B en el cierre de sesión; CANCELACION_TARDIA, D cuando el socio cancela con menos
 * de 3 h (R15). Los dos cuentan igual para R4 (decisión 0012, punto 6).
 */
public enum MotivoInasistencia {
    NO_ASISTIO,
    CANCELACION_TARDIA
}

package ar.edu.utn.frc.club.equipamiento.equipo;

import java.util.EnumSet;
import java.util.Set;

/** Anexo A.2. Un equipo AMBAS sirve para objetos brillantes (PLANETARIA) y de cielo profundo (R5). */
public enum Aptitud {
    PLANETARIA,
    CIELO_PROFUNDO,
    AMBAS;

    /**
     * Aptitudes de los equipos que sirven para lo que se pide (Anexo A.3): pedir PLANETARIA o
     * CIELO_PROFUNDO devuelve también los AMBAS; pedir AMBAS, solo los AMBAS.
     */
    public Set<Aptitud> compatibles() {
        return this == AMBAS ? EnumSet.of(AMBAS) : EnumSet.of(this, AMBAS);
    }
}

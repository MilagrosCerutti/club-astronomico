package ar.edu.utn.frc.club.socios.habilitacion;

/** Anexo A.2. AVANZADA incluye a BASICA (R3). */
public enum TipoHabilitacion {
    BASICA,
    AVANZADA;

    /**
     * R3: si esta habilitación alcanza para un equipo que pide la otra. AVANZADA alcanza para las dos;
     * BASICA, solo para BASICA.
     */
    public boolean incluye(TipoHabilitacion pedida) {
        return this == AVANZADA || this == pedida;
    }
}

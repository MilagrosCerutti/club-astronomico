package ar.edu.utn.frc.club.observaciones.cierre;

import java.time.Instant;

/** Cierre automático del proceso B (Anexo A.6, dueña B). Contrato creado por D en la Fase 1. */
public interface CierreService {

    /** FINALIZADA con indicador, 24 h después del turno. */
    void cerrarAutomaticamente(Instant ahora);
}

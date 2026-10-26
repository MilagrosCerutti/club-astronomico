package ar.edu.utn.frc.club.observaciones.noche;

/** Acciones sobre noches públicas que piden otros paquetes (Anexo A.6, dueña A). Contrato creado por D en la Fase 1. */
public interface NochePublicaService {

    /** R20, en noches PROGRAMADAS futuras. */
    void quitarEquipo(Long equipoId);

    /** R19. */
    void evaluarNochesProximas();

    void finalizarNochesTerminadas();
}

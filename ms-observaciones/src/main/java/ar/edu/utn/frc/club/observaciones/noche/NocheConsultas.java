package ar.edu.utn.frc.club.observaciones.noche;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * Lecturas de noches públicas para otros paquetes (Anexo A.6, dueña A). Solo depende del repositorio,
 * para que no haya ciclos entre beans (plan 1). Contrato creado por D en la Fase 1 (plan 2.5).
 */
public interface NocheConsultas {

    /** Noche PROGRAMADA que usa el equipo en esa franja (R17). */
    boolean equipoComprometido(Long equipoId, FranjaHoraria franja);

    boolean instructorComprometido(String instructorSub, FranjaHoraria franja);
}

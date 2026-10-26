package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * Lecturas de reservas para otros paquetes (Anexo A.6). Solo depende del repositorio, para que no haya
 * ciclos entre beans (plan 1). "Activa" = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE.
 */
public interface ReservaConsultas {

    /** excluirReservaId: null si no hay que excluir ninguna (al modificar, la propia reserva). */
    boolean equipoTieneReservaActiva(Long equipoId, FranjaHoraria franja, Long excluirReservaId);

    List<Reserva> futurasActivasDeEquipo(Long equipoId);

    /** CONFIRMADA o CONDICIONAL con fin < finAnteriorA. */
    List<Reserva> pendientesDeCierre(Instant finAnteriorA);
}

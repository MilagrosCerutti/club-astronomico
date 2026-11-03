package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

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

    /** Adición a A.6 para el cierre de sesión, que responde el 404 si está vacío (decisión 0015, punto 1). */
    Optional<Reserva> buscarPorId(Long id);

    // Adiciones de la decisión 0017, punto 3: las usa la reevaluación horaria. Las firmas de A.6 no cambian.

    /** Ids de las activas con inicio > ahora, ordenados por inicio y id. */
    List<Long> futurasActivas(Instant ahora);

    /** Ids de las REACOMODO_PENDIENTE con inicio <= ahora, ordenados por inicio y id. */
    List<Long> reacomodosEmpezados(Instant ahora);

    /** Equipos, sin repetir y ordenados, de las CONFIRMADA o CONDICIONAL con inicio > ahora. */
    List<Long> equiposConReservasFuturas(Instant ahora);
}

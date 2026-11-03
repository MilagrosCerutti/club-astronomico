package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * Lecturas de reservas para A (noches) y B (cierre y reasignación). Solo depende del repositorio y del Clock,
 * que es configuración y no un servicio: no arma ciclos (plan 1). Sin @Profile y sin fake: depende solo de
 * PostgreSQL, que existe también con el perfil fake (decisión 0008, punto 2, que modifica la 0005).
 */
@Component
public class ReservaConsultasImpl implements ReservaConsultas {

    /** R2 y R17: activa = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE (Anexo A.6). */
    static final Set<EstadoReserva> ACTIVAS =
            Set.of(EstadoReserva.CONFIRMADA, EstadoReserva.CONDICIONAL, EstadoReserva.REACOMODO_PENDIENTE);

    /** Proceso B, paso 6: las que se pueden cerrar (REACOMODO_PENDIENTE no se cierra, dominio §11). */
    private static final Set<EstadoReserva> SIN_CERRAR = Set.of(EstadoReserva.CONFIRMADA, EstadoReserva.CONDICIONAL);

    private final ReservaRepository repositorio;
    private final Clock reloj;

    public ReservaConsultasImpl(ReservaRepository repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Override
    public boolean equipoTieneReservaActiva(Long equipoId, FranjaHoraria franja, Long excluirReservaId) {
        Objects.requireNonNull(equipoId, "equipoId");
        Objects.requireNonNull(franja, "franja");
        return repositorio.existeSuperpuesta(equipoId, ACTIVAS, franja.inicio(), franja.fin(), excluirReservaId);
    }

    /** Futura = el turno todavía no empezó (inicio > ahora), ordenadas por inicio y id (decisión 0008, punto 3). */
    @Override
    public List<Reserva> futurasActivasDeEquipo(Long equipoId) {
        Objects.requireNonNull(equipoId, "equipoId");
        return repositorio.buscarFuturasDeEquipo(equipoId, ACTIVAS, reloj.instant());
    }

    /** fin < finAnteriorA, estricto como A.6 y el dominio (decisión 0008, punto 4). Ordenadas por fin y id. */
    @Override
    public List<Reserva> pendientesDeCierre(Instant finAnteriorA) {
        Objects.requireNonNull(finAnteriorA, "finAnteriorA");
        return repositorio.buscarTerminadasAntesDe(SIN_CERRAR, finAnteriorA);
    }

    @Override
    public Optional<Reserva> buscarPorId(Long reservaId) {
        Objects.requireNonNull(reservaId, "reservaId");
        return repositorio.findById(reservaId);
    }

    /** Recibe ahora, en lugar de leer el Clock, para que toda la pasada use el mismo instante (decisión 0017, punto 2). */
    @Override
    public List<Long> futurasActivas(Instant ahora) {
        Objects.requireNonNull(ahora, "ahora");
        return repositorio.buscarIdsFuturas(ACTIVAS, ahora);
    }

    /** inicio <= ahora es lo contrario de "futura" (decisión 0008, punto 3): cada reserva cae en una sola consulta. */
    @Override
    public List<Long> reacomodosEmpezados(Instant ahora) {
        Objects.requireNonNull(ahora, "ahora");
        return repositorio.buscarIdsEmpezadas(EstadoReserva.REACOMODO_PENDIENTE, ahora);
    }

    /** Sin REACOMODO_PENDIENTE: esas ya están esperando equipo, y las reintenta la reasignación de a una. */
    @Override
    public List<Long> equiposConReservasFuturas(Instant ahora) {
        Objects.requireNonNull(ahora, "ahora");
        return repositorio.buscarEquiposConFuturas(SIN_CERRAR, ahora);
    }
}

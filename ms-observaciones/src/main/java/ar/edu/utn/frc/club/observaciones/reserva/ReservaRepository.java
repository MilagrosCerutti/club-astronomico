package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a la tabla de reservas. Lo usan ReservaConsultasImpl, ReservaComandosImpl y ReservaService (D). */
public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    /** GET /api/reservas de INSTRUCTOR y COMISION: sin paginar y ordenado por id (decisión 0014, punto 3). */
    List<Reserva> findAllByOrderByIdAsc();

    /** GET /api/reservas de un SOCIO: las propias, en cualquier estado. */
    List<Reserva> findBySocioIdOrderByIdAsc(String socioId);

    /**
     * Superposición semiabierta, igual que FranjaHoraria.seSuperpone: [inicio, fin) choca con [r.inicio, r.fin)
     * si r.inicio < fin y inicio < r.fin, así dos turnos contiguos no chocan. El "is null" explícito hace falta
     * porque en SQL "r.id <> null" nunca es verdadero: sin él, sin reserva a excluir no encontraría ninguna.
     */
    @Query("""
            select count(r) > 0 from Reserva r
            where r.equipoId = :equipoId
              and r.estado in :estados
              and r.inicio < :fin and :inicio < r.fin
              and (:excluirReservaId is null or r.id <> :excluirReservaId)
            """)
    boolean existeSuperpuesta(@Param("equipoId") Long equipoId, @Param("estados") Collection<EstadoReserva> estados,
                              @Param("inicio") Instant inicio, @Param("fin") Instant fin,
                              @Param("excluirReservaId") Long excluirReservaId);

    /**
     * R2: una reserva cuenta en la semana que contiene su inicio, también si termina en la siguiente (decisión 0013,
     * punto 7). Por eso compara solo r.inicio: con la superposición de arriba, contaría en las dos semanas.
     */
    @Query("""
            select count(r) from Reserva r
            where r.socioId = :socioId
              and r.estado in :estados
              and r.inicio >= :desde and r.inicio < :hasta
              and (:excluirReservaId is null or r.id <> :excluirReservaId)
            """)
    long contarDeSocioEnSemana(@Param("socioId") String socioId, @Param("estados") Collection<EstadoReserva> estados,
                               @Param("desde") Instant desde, @Param("hasta") Instant hasta,
                               @Param("excluirReservaId") Long excluirReservaId);

    @Query("""
            select r from Reserva r
            where r.equipoId = :equipoId and r.estado in :estados and r.inicio > :ahora
            order by r.inicio, r.id
            """)
    List<Reserva> buscarFuturasDeEquipo(@Param("equipoId") Long equipoId,
                                        @Param("estados") Collection<EstadoReserva> estados,
                                        @Param("ahora") Instant ahora);

    @Query("""
            select r from Reserva r
            where r.estado in :estados and r.fin < :finAnteriorA
            order by r.fin, r.id
            """)
    List<Reserva> buscarTerminadasAntesDe(@Param("estados") Collection<EstadoReserva> estados,
                                          @Param("finAnteriorA") Instant finAnteriorA);

    @Query("""
            select r.id from Reserva r
            where r.estado in :estados and r.inicio > :ahora
            order by r.inicio, r.id
            """)
    List<Long> buscarIdsFuturas(@Param("estados") Collection<EstadoReserva> estados, @Param("ahora") Instant ahora);

    @Query("""
            select r.id from Reserva r
            where r.estado = :estado and r.inicio <= :ahora
            order by r.inicio, r.id
            """)
    List<Long> buscarIdsEmpezadas(@Param("estado") EstadoReserva estado, @Param("ahora") Instant ahora);

    @Query("""
            select distinct r.equipoId from Reserva r
            where r.estado in :estados and r.inicio > :ahora
            order by r.equipoId
            """)
    List<Long> buscarEquiposConFuturas(@Param("estados") Collection<EstadoReserva> estados,
                                       @Param("ahora") Instant ahora);
}

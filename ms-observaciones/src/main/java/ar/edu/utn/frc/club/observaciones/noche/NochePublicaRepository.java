package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Acceso a la tabla de noches públicas (dueña A). Lo usan NocheConsultasImpl y NochePublicaServiceImpl. */
public interface NochePublicaRepository extends JpaRepository<NochePublica, Long> {

    /**
     * La noche con su fila bloqueada hasta que termine la transacción (decisión 0026, punto 1): quien la pide después
     * espera, y lee lo que el primero guardó. Es aparte de findById para que las lecturas no bloqueen. Sin @EntityGraph:
     * PostgreSQL no admite el bloqueo sobre el lado opcional de un join. Nunca con una llamada remota en curso.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NochePublica n where n.id = :id")
    Optional<NochePublica> buscarBloqueada(@Param("id") Long id);

    /** Todas, por id (decisión 0024, punto 9). El EntityGraph trae los equipos en la misma consulta: sin él, serían una más por noche. */
    @EntityGraph(attributePaths = "equipos")
    List<NochePublica> findAllByOrderByIdAsc();

    /** Los ids de las noches en esos estados que ya terminaron (0028-noches-r19-r20.md, punto 10): con fin == ahora, ya terminó. */
    @Query("select n.id from NochePublica n where n.estado in :estados and n.fin <= :ahora")
    List<Long> idsTerminadas(@Param("estados") Collection<EstadoNoche> estados, @Param("ahora") Instant ahora);

    /**
     * Las noches en ese estado que no terminaron, con sus equipos (0028-noches-r19-r20.md, puntos 3 y 10). Se leen sin
     * transacción y los equipos son LAZY: sin el EntityGraph, leerlos fallaría. Por id, para que la pasada sea repetible.
     */
    @EntityGraph(attributePaths = "equipos")
    List<NochePublica> findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche estado, Instant ahora);

    /**
     * Las noches que usan el equipo, en esos estados. No filtra por franja: la superposición la decide
     * FranjaHoraria.seSuperpone en NocheConsultasImpl. El distinct evita repetir una noche si el join encuentra
     * más de una fila de la misma noche.
     */
    @Query("""
            select distinct n from NochePublica n join n.equipos e
            where e.equipoId = :equipoId and n.estado in :estados
            """)
    List<NochePublica> buscarConEquipo(@Param("equipoId") Long equipoId,
                                       @Param("estados") Collection<EstadoNoche> estados);

    /** Lo mismo que buscarConEquipo, para el instructor de alguno de los equipos. */
    @Query("""
            select distinct n from NochePublica n join n.equipos e
            where e.instructorSub = :instructorSub and n.estado in :estados
            """)
    List<NochePublica> buscarConInstructor(@Param("instructorSub") String instructorSub,
                                           @Param("estados") Collection<EstadoNoche> estados);

    /**
     * Las noches en ese estado que usan el equipo y no terminaron (0028-noches-r19-r20.md, punto 10): incluye las que ya
     * empezaron. El distinct evita repetir una noche.
     */
    @Query("""
            select distinct n.id from NochePublica n join n.equipos e
            where e.equipoId = :equipoId and n.estado = :estado and n.fin > :ahora
            """)
    List<Long> idsSinTerminarConEquipo(@Param("equipoId") Long equipoId, @Param("estado") EstadoNoche estado,
                                       @Param("ahora") Instant ahora);
}

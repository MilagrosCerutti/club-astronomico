package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a la tabla de noches públicas (dueña A). Lo usan NocheConsultasImpl y NochePublicaServiceImpl. */
public interface NochePublicaRepository extends JpaRepository<NochePublica, Long> {

    /** Todas, por id (decisión 0024, punto 9). El EntityGraph trae los equipos en la misma consulta: sin él, serían una más por noche. */
    @EntityGraph(attributePaths = "equipos")
    List<NochePublica> findAllByOrderByIdAsc();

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
     * Hay una noche en ese estado que usa el equipo y todavía no terminó (fin > ahora): incluye las que ya
     * empezaron. Acá no se comparan dos franjas, solo se pregunta si la noche terminó, así que no hace falta
     * seSuperpone. El distinct cuenta noches y no filas del join.
     */
    @Query("""
            select count(distinct n) > 0 from NochePublica n join n.equipos e
            where e.equipoId = :equipoId and n.estado = :estado and n.fin > :ahora
            """)
    boolean existeSinTerminarConEquipo(@Param("equipoId") Long equipoId, @Param("estado") EstadoNoche estado,
                                       @Param("ahora") Instant ahora);
}

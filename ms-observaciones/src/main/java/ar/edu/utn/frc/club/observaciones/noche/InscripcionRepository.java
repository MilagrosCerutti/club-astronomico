package ar.edu.utn.frc.club.observaciones.noche;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Acceso a la tabla de inscripciones (dueña A). Cada consulta se agrega con la operación que la usa. */
public interface InscripcionRepository extends JpaRepository<Inscripcion, Long> {

    /** R18: a lo sumo una inscripción no cancelada por persona y noche. Con CANCELADA como estado excluido. */
    boolean existsByNocheIdAndVisitanteSubAndEstadoNot(Long nocheId, String visitanteSub, EstadoInscripcion estado);

    long countByNocheIdAndEstado(Long nocheId, EstadoInscripcion estado);

    /** El mayor orden de la noche, contando las CANCELADA (decisión 0026, punto 3), o 0 si no tiene inscripciones. */
    @Query("select coalesce(max(i.orden), 0) from Inscripcion i where i.nocheId = :nocheId")
    int ultimoOrden(@Param("nocheId") Long nocheId);

    /** Por los dos campos: un id de otra noche no se encuentra (decisión 0026, punto 5). */
    Optional<Inscripcion> findByIdAndNocheId(Long id, Long nocheId);

    /** La primera de la lista de espera es la de menor orden (Anexo C.7). */
    Optional<Inscripcion> findFirstByNocheIdAndEstadoOrderByOrdenAsc(Long nocheId, EstadoInscripcion estado);

    /** Las de ese estado, por orden: R20 devuelve a la lista las que pasan el cupo nuevo (0027-noches-r19-r20.md, punto 8). */
    List<Inscripcion> findByNocheIdAndEstadoOrderByOrdenAsc(Long nocheId, EstadoInscripcion estado);

    /** Todas las de la noche, también las CANCELADA (decisión 0026, punto 11). */
    List<Inscripcion> findByNocheIdOrderByOrdenAsc(Long nocheId);

    /** Todas las de la persona, también las CANCELADA (decisión 0026, punto 11). */
    List<Inscripcion> findByVisitanteSubOrderByIdAsc(String visitanteSub);

    /** Una fila por noche y estado, para el listado de noches: con una sola consulta, y no dos por cada noche. */
    @Query("""
            select new ar.edu.utn.frc.club.observaciones.noche.ConteoInscripciones(i.nocheId, i.estado, count(i))
            from Inscripcion i
            group by i.nocheId, i.estado
            """)
    List<ConteoInscripciones> contarPorNocheYEstado();
}

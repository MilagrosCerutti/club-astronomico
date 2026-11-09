package ar.edu.utn.frc.club.observaciones.noche;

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
}

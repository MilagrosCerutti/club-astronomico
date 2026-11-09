package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a la tabla de inscripciones (dueña A). Cada consulta se agrega con la operación que la usa. */
public interface InscripcionRepository extends JpaRepository<Inscripcion, Long> {
}

package ar.edu.utn.frc.club.socios.habilitacion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HabilitacionRepository extends JpaRepository<Habilitacion, Long> {

    /** Spring Data arma la consulta por el nombre: socio.id = ?. */
    List<Habilitacion> findBySocioId(String socioId);

    /** GET /api/socios/{id}/habilitaciones: las listas van ordenadas por id (decisión 0022, punto 4). */
    List<Habilitacion> findBySocioIdOrderByIdAsc(String socioId);
}

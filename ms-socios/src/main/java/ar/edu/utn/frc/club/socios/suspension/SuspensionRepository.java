package ar.edu.utn.frc.club.socios.suspension;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Sin consulta propia de vigencia: se traen las suspensiones del socio y Suspension.estaVigente decide,
 * con el Clock (documento 04, 4.2).
 */
public interface SuspensionRepository extends JpaRepository<Suspension, Long> {

    /** Spring Data arma la consulta por el nombre: socio.id = ?. */
    List<Suspension> findBySocioId(String socioId);

    /** GET /api/socios/{id}/suspensiones: las listas van ordenadas por id (decisión 0022, punto 4). */
    List<Suspension> findBySocioIdOrderByIdAsc(String socioId);
}

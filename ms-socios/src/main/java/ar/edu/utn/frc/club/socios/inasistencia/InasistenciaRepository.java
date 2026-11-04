package ar.edu.utn.frc.club.socios.inasistencia;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Sin consulta propia de la ventana: se traen las inasistencias del socio e Inasistencia.cuentaEnVentanaDe decide
 * (documento 05, 4.2).
 */
public interface InasistenciaRepository extends JpaRepository<Inasistencia, Long> {

    /** La idempotencia: si la reserva ya tiene una inasistencia, el pedido es una repetición. */
    Optional<Inasistencia> findByReservaId(Long reservaId);

    /** Spring Data arma la consulta por el nombre: socio.id = ?. */
    List<Inasistencia> findBySocioId(String socioId);

    /** GET /api/socios/{id}/inasistencias: las listas van ordenadas por id (decisión 0022, punto 4). */
    List<Inasistencia> findBySocioIdOrderByIdAsc(String socioId);
}

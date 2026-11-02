package ar.edu.utn.frc.club.socios.habilitacion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HabilitacionRepository extends JpaRepository<Habilitacion, Long> {

    /** Spring Data arma la consulta por el nombre: socio.id = ?. */
    List<Habilitacion> findBySocioId(String socioId);
}

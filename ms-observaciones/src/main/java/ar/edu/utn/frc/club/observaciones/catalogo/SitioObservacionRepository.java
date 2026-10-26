package ar.edu.utn.frc.club.observaciones.catalogo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SitioObservacionRepository extends JpaRepository<SitioObservacion, Long> {
    List<SitioObservacion> findAllByOrderByIdAsc();
}

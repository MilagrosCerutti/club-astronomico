package ar.edu.utn.frc.club.observaciones.catalogo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObjetoCelesteRepository extends JpaRepository<ObjetoCeleste, Long> {
    List<ObjetoCeleste> findAllByOrderByIdAsc();
}

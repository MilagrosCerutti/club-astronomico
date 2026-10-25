package ar.edu.utn.frc.club.equipamiento.danio;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroDanioRepository extends JpaRepository<RegistroDanio, Long> {

    List<RegistroDanio> findByEquipoIdOrderByFechaAscIdAsc(Long equipoId);
}

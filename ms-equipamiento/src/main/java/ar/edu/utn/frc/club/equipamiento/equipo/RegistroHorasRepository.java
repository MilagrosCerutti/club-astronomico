package ar.edu.utn.frc.club.equipamiento.equipo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroHorasRepository extends JpaRepository<RegistroHoras, Long> {

    Optional<RegistroHoras> findByReservaId(Long reservaId);
}

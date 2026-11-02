package ar.edu.utn.frc.club.socios.socio;

import org.springframework.data.jpa.repository.JpaRepository;

/** El id es el sub del JWT (String). */
public interface SocioRepository extends JpaRepository<Socio, String> {
}

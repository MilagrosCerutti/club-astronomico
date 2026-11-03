package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a la tabla de noches públicas (dueña A). Lo usan NocheConsultasImpl y NochePublicaServiceImpl. */
public interface NochePublicaRepository extends JpaRepository<NochePublica, Long> {
}

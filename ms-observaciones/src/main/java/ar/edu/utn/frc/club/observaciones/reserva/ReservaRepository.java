package ar.edu.utn.frc.club.observaciones.reserva;

import org.springframework.data.jpa.repository.JpaRepository;

/** Acceso a la tabla de reservas. Lo usan ReservaConsultasImpl, ReservaComandosImpl y ReservaService (D). */
public interface ReservaRepository extends JpaRepository<Reserva, Long> {
}

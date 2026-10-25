package ar.edu.utn.frc.club.equipamiento.evento;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoPendienteRepository extends JpaRepository<EventoPendiente, Long> {

    /** Los que faltan entregar, en el orden en que ocurrieron. */
    List<EventoPendiente> findByEntregadoFalseOrderByIdAsc();
}

package ar.edu.utn.frc.club.equipamiento.evento;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;

/** Crea el evento pendiente cuando un equipo deja de estar operativo (C.8). */
@Service
public class EventoService {

    private final EventoPendienteRepository eventos;
    private final Clock clock;

    public EventoService(EventoPendienteRepository eventos, Clock clock) {
        this.eventos = eventos;
        this.clock = clock;
    }

    /**
     * MANDATORY: tiene que ejecutarse dentro de la transacción que cambió el estado del equipo, y si no
     * hay una, falla. Así el cambio y el evento se confirman o se deshacen juntos (proceso C, paso 5);
     * nadie puede crear un evento suelto por error. Lo llaman EquipoService y DanioService.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public EventoPendiente registrar(Equipo equipo, MotivoEventoEquipo motivo) {
        return eventos.save(new EventoPendiente(UUID.randomUUID(), equipo.getId(), equipo.getEstado(), motivo,
                clock.instant()));
    }
}

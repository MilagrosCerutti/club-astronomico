package ar.edu.utn.frc.club.equipamiento.evento;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

/**
 * Entrega los eventos pendientes a ms-observaciones (proceso C, paso 5; dominio, sección 8). Es el único
 * que los manda (decisión 0003, punto 2): cada minuto, en orden de ocurrencia.
 *
 * Sin @Transactional: la llamada HTTP puede tardar hasta el timeout y no tiene sentido tener una
 * transacción abierta mientras tanto. Cada evento se guarda por su cuenta con save() después de la llamada.
 */
@Component
public class ReintentoEventosTarea {

    private static final Logger log = LoggerFactory.getLogger(ReintentoEventosTarea.class);

    private final EventoPendienteRepository eventos;
    private final ObservacionesClient observaciones;
    private final Clock clock;

    public ReintentoEventosTarea(EventoPendienteRepository eventos, ObservacionesClient observaciones, Clock clock) {
        this.eventos = eventos;
        this.observaciones = observaciones;
        this.clock = clock;
    }

    /**
     * Si un evento falla, se sigue con los demás: así uno que ms-observaciones rechaza siempre no frena a
     * los otros. El orden entre eventos no importa para la reasignación, que mira el estado actual del equipo.
     */
    @Scheduled(cron = "${eventos.reintento.cron}")
    public void entregarPendientes() {
        for (EventoPendiente evento : eventos.findByEntregadoFalseOrderByIdAsc()) {
            try {
                observaciones.avisar(evento);
                evento.marcarEntregado(clock.instant());
                log.info("Evento {} entregado: equipo {} {} ({}), intento {}", evento.getEventoId(),
                        evento.getEquipoId(), evento.getEstadoNuevo(), evento.getMotivo(), evento.getIntentos());
            } catch (RuntimeException ex) {
                evento.registrarFallo(describir(ex));
                log.warn("Evento {} sigue pendiente (intento {}): {}", evento.getEventoId(), evento.getIntentos(),
                        evento.getUltimoError());
            }
            eventos.save(evento);
        }
    }

    private static String describir(RuntimeException ex) {
        if (ex instanceof RestClientResponseException respuesta) {
            return "ms-observaciones respondió " + respuesta.getStatusCode().value();
        }
        return ex.getClass().getSimpleName() + ": " + ex.getMessage();
    }
}

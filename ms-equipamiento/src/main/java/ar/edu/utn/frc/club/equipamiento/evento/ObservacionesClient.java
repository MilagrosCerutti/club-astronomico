package ar.edu.utn.frc.club.equipamiento.evento;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import ar.edu.utn.frc.club.equipamiento.evento.dto.EventoEquipoDTO;

/**
 * Avisa a ms-observaciones que un equipo dejó de estar operativo (Anexo A.3). ms-observaciones responde
 * 202 después de reasignar; cualquier otra cosa es una excepción: 4xx/5xx (RestClientResponseException),
 * sin conexión o timeout (ResourceAccessException), o sin token (OAuth2AuthorizationException).
 * No reintenta: el reintento es la tarea programada (decisión 0003, punto 2).
 */
@Component
public class ObservacionesClient {

    static final String RUTA = "/internal/eventos/equipos-no-operativos";

    private final RestClient cliente;

    public ObservacionesClient(RestClient clienteObservaciones) {
        this.cliente = clienteObservaciones;
    }

    public void avisar(EventoPendiente evento) {
        cliente.post().uri(RUTA).body(EventoEquipoDTO.desde(evento)).retrieve().toBodilessEntity();
    }
}

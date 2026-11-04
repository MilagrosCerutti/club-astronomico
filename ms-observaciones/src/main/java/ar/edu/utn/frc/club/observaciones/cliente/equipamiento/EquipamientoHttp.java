package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto.DanioDTO;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto.EquipoRespuesta;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto.HorasDTO;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/**
 * Llamadas HTTP a los endpoints internos de ms-equipamiento (Anexo A.3), con @Retry y @CircuitBreaker de la
 * instancia "equipamiento" (clientes.yml, A.7). El token lo pone TokenInterceptor: GET = consulta, POST = acción.
 * <p>
 * Es un bean aparte de EquipamientoClientImpl porque las anotaciones funcionan con un proxy de Spring: si la
 * traducción de errores llamara a estos métodos desde la misma clase, la llamada no pasaría por el proxy y no se
 * reintentaría. Acá salen las excepciones crudas de RestClient; EquipamientoClientImpl traduce lo que queda
 * después de los reintentos.
 */
@Component
@Profile("!fake")
public class EquipamientoHttp {

    static final String INSTANCIA = "equipamiento";
    static final String MODIFICACION_CONCURRENTE = "MODIFICACION_CONCURRENTE";

    private final RestClient cliente;

    public EquipamientoHttp(RestClient clienteEquipamiento) {
        this.cliente = clienteEquipamiento;
    }

    /**
     * El JSON de EquipoDTO se lee en EquipoRespuesta y se pasa a Equipo: un campo faltante falla adentro del
     * @Retry, igual que un JSON mal formado (decisión 0022).
     */
    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public Equipo obtenerEquipo(Long id) {
        EquipoRespuesta respuesta = cliente.get().uri("/internal/equipos/{id}", id).retrieve()
                .body(EquipoRespuesta.class);
        if (respuesta == null) {
            throw new RestClientException("ms-equipamiento respondió sin cuerpo para el equipo " + id);
        }
        return respuesta.aEquipo();
    }

    /** Un parámetro null no viaja (en el endpoint son opcionales). La lista llega ordenada por id y con los AMBAS. */
    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud) {
        List<EquipoRespuesta> equipos = cliente.get()
                .uri(uri -> uri.path("/internal/equipos")
                        .queryParamIfPresent("tipo", Optional.ofNullable(tipo))
                        .queryParamIfPresent("aptitud", Optional.ofNullable(aptitud))
                        .queryParam("estado", EstadoEquipo.OPERATIVO)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<List<EquipoRespuesta>>() {
                });
        if (equipos == null) {
            throw new RestClientException("ms-equipamiento respondió sin cuerpo la búsqueda de equipos");
        }
        return equipos.stream().map(EquipoRespuesta::aEquipo).toList();
    }

    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public void registrarHoras(Long equipoId, Long reservaId, double horas) {
        enviar(cliente.post().uri("/internal/equipos/{id}/horas", equipoId).body(new HorasDTO(reservaId, horas)));
    }

    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion) {
        enviar(cliente.post().uri("/internal/equipos/{id}/danios", equipoId)
                .body(new DanioDTO(reservaId, reportadoPor, descripcion)));
    }

    /**
     * La respuesta se descarta (la interfaz devuelve void, A.6). Solo horas y daño pueden responder el 409 de
     * concurrencia (decisión 0003, punto 7): se convierte en una excepción que el retry sí reintenta. Cualquier
     * otro 409 sigue siendo un 4xx y no se reintenta.
     */
    private void enviar(RestClient.RequestBodySpec pedido) {
        try {
            pedido.retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Conflict e) {
            if (esModificacionConcurrente(e)) {
                throw new ModificacionConcurrenteException(e);
            }
            throw e;
        }
    }

    /** El ProblemDetail de A.4 lleva "codigo" como propiedad extra. */
    private static boolean esModificacionConcurrente(HttpClientErrorException e) {
        ProblemDetail problema = e.getResponseBodyAs(ProblemDetail.class);
        return problema != null && problema.getProperties() != null
                && MODIFICACION_CONCURRENTE.equals(problema.getProperties().get("codigo"));
    }
}

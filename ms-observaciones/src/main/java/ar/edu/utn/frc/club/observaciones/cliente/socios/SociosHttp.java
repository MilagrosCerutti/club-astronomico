package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.observaciones.cliente.socios.dto.ElegibilidadRespuesta;
import ar.edu.utn.frc.club.observaciones.cliente.socios.dto.InasistenciaDTO;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/**
 * Llamadas HTTP a los endpoints internos de ms-socios (Anexo A.3), con @Retry y @CircuitBreaker de la instancia
 * "socios" (clientes.yml, A.7). El token lo pone TokenInterceptor: la elegibilidad es GET (token de la persona, o de
 * servicio si no hay persona) y la inasistencia es POST (siempre de servicio).
 * <p>
 * Es un bean aparte de SociosClientImpl, como EquipamientoHttp (decisión 0006, punto 6): las anotaciones funcionan con
 * un proxy de Spring, y una llamada dentro de la misma clase no pasaría por él. Acá salen las excepciones crudas de
 * RestClient; SociosClientImpl traduce lo que queda después de los reintentos.
 */
@Component
@Profile("!fake")
public class SociosHttp {

    static final String INSTANCIA = "socios";

    private final RestClient cliente;

    public SociosHttp(RestClient clienteSocios) {
        this.cliente = clienteSocios;
    }

    /**
     * Sin habilitación, el parámetro no viaja. El JSON se lee en ElegibilidadRespuesta y se pasa a Elegibilidad acá,
     * dentro del @Retry: una respuesta sin cuerpo o con un campo obligatorio ausente se reintenta y cuenta en el
     * circuito como cualquier otra falla de ms-socios (decisión 0022, punto 2).
     */
    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion) {
        ElegibilidadRespuesta respuesta = cliente.get()
                .uri(uri -> uri.path("/internal/socios/{sub}/elegibilidad")
                        .queryParamIfPresent("habilitacion", Optional.ofNullable(habilitacion))
                        .build(socioId))
                .retrieve()
                .body(ElegibilidadRespuesta.class);
        if (respuesta == null) {
            throw new RestClientException("ms-socios respondió sin cuerpo la elegibilidad");
        }
        return respuesta.aElegibilidad();
    }

    /** Responde 201 o 200 (A.3). La respuesta es informativa y se descarta: la interfaz devuelve void (A.6). */
    @Retry(name = INSTANCIA)
    @CircuitBreaker(name = INSTANCIA)
    public void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo) {
        cliente.post().uri("/internal/socios/{sub}/inasistencias", socioId)
                .body(new InasistenciaDTO(reservaId, fecha, motivo))
                .retrieve()
                .toBodilessEntity();
    }
}

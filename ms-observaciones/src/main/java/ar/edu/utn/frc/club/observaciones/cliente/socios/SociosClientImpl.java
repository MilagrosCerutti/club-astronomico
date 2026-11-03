package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;
import java.util.function.Supplier;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

/**
 * Cliente real de ms-socios (Anexo A.6, dueña A). Llama a SociosHttp, que ya reintentó, y traduce lo que queda con el
 * criterio de EquipamientoClientImpl (decisión 0006, punto 5):
 * <ul>
 *   <li>404 → SocioNoEncontradoException (404 SOCIO_NO_ENCONTRADO, A.4), igual que el fake. Cómo la traduce cada
 *       llamadora lo deciden las decisiones 0013, 0014 y 0015. Se lanza acá y no en SociosHttp: clientes.yml ignora
 *       HttpClientErrorException y no esta excepción, así que adentro se reintentaría y contaría para abrir el
 *       circuito (decisión 0013, punto 5).</li>
 *   <li>Timeout, conexión rechazada, 5xx, circuito abierto o sin token de servicio → 503 SERVICIO_NO_DISPONIBLE
 *       (A.6). Cada llamadora decide qué hacer (dominio §8).</li>
 *   <li>Otro 4xx (400, 401, 403) → sin traducir: es un error nuestro, y el manejador de commons responde
 *       500 ERROR_INTERNO.</li>
 * </ul>
 */
@Component
@Profile("!fake")
public class SociosClientImpl implements SociosClient {

    private final SociosHttp http;

    public SociosClientImpl(SociosHttp http) {
        this.http = http;
    }

    @Override
    public Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion) {
        return traducir(socioId, () -> http.consultarElegibilidad(socioId, habilitacion));
    }

    @Override
    public void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo) {
        traducir(socioId, () -> {
            http.registrarInasistencia(socioId, reservaId, fecha, motivo);
            return null;
        });
    }

    /** Las dos rutas llevan el sub: un 404 siempre es "ese socio no existe" (A.3). */
    private static <T> T traducir(String socioId, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                throw new SocioNoEncontradoException(socioId);
            }
            throw e;
        } catch (RestClientException | CallNotPermittedException | OAuth2AuthorizationException e) {
            throw new ServicioNoDisponibleException("ms-socios no está disponible", e);
        }
    }
}

package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

/**
 * Cliente real de ms-equipamiento (Anexo A.6, dueña B). Llama a EquipamientoHttp, que ya reintentó, y traduce lo
 * que queda (decisión 0006):
 * <ul>
 *   <li>404 → 404 EQUIPO_NO_ENCONTRADO (A.4), igual que el fake.</li>
 *   <li>Timeout, conexión rechazada, 5xx, circuito abierto, sin token de servicio, o el 409 de concurrencia
 *       después de los 4 intentos → 503 SERVICIO_NO_DISPONIBLE (A.6). Cada llamadora decide qué hacer (dominio §8).</li>
 *   <li>Otro 4xx (400, 401, 403, otro 409) → sin traducir: es un error nuestro, y el manejador de commons
 *       responde 500 ERROR_INTERNO.</li>
 * </ul>
 */
@Component
@Profile("!fake")
public class EquipamientoClientImpl implements EquipamientoClient {

    static final String EQUIPO_NO_ENCONTRADO = "EQUIPO_NO_ENCONTRADO";

    private final EquipamientoHttp http;

    public EquipamientoClientImpl(EquipamientoHttp http) {
        this.http = http;
    }

    @Override
    public Equipo obtenerEquipo(Long id) {
        return traducir(id, () -> http.obtenerEquipo(id));
    }

    @Override
    public List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud) {
        // Sin equipo en la ruta: un 404 acá no es "equipo no encontrado"
        return traducir(null, () -> http.buscarOperativos(tipo, aptitud));
    }

    @Override
    public void registrarHoras(Long equipoId, Long reservaId, double horas) {
        traducir(equipoId, () -> {
            http.registrarHoras(equipoId, reservaId, horas);
            return null;
        });
    }

    @Override
    public void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion) {
        traducir(equipoId, () -> {
            http.reportarDanio(equipoId, reservaId, reportadoPor, descripcion);
            return null;
        });
    }

    /** equipoId: el de la ruta, para el 404; null si la ruta no tiene equipo. */
    private static <T> T traducir(Long equipoId, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (HttpClientErrorException e) {
            if (equipoId != null && e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                throw new RecursoNoEncontradoException(EQUIPO_NO_ENCONTRADO, "No existe el equipo " + equipoId);
            }
            throw e;
        } catch (RestClientException | CallNotPermittedException | ModificacionConcurrenteException
                 | OAuth2AuthorizationException e) {
            throw new ServicioNoDisponibleException("ms-equipamiento no está disponible", e);
        }
    }
}

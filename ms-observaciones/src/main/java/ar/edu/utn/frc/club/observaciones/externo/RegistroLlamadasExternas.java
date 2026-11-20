package ar.edu.utn.frc.club.observaciones.externo;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Registra cada llamada saliente a una API pública: servicio, método, destino, estado y duración (apunte 18).
 * El destino se escribe sin parámetros de consulta, para no volcar coordenadas ni pedidos completos en el log.
 */
public class RegistroLlamadasExternas implements ClientHttpRequestInterceptor {
    private static final Logger LOG = LoggerFactory.getLogger(RegistroLlamadasExternas.class);

    private final String servicio;

    public RegistroLlamadasExternas(String servicio) {
        this.servicio = servicio;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest pedido, byte[] cuerpo, ClientHttpRequestExecution ejecucion)
            throws IOException {
        long inicio = System.nanoTime();
        try {
            ClientHttpResponse respuesta = ejecucion.execute(pedido, cuerpo);
            long milisegundos = duracionEnMilisegundos(inicio);
            if (respuesta.getStatusCode().is2xxSuccessful()) {
                LOG.info("Llamada externa a {}: {} {} respondió {} en {} ms", servicio, pedido.getMethod(),
                        destino(pedido.getURI()), respuesta.getStatusCode().value(), milisegundos);
            } else {
                LOG.warn("Llamada externa a {}: {} {} respondió {} en {} ms", servicio, pedido.getMethod(),
                        destino(pedido.getURI()), respuesta.getStatusCode().value(), milisegundos);
            }
            return respuesta;
        } catch (IOException | RuntimeException error) {
            LOG.warn("Llamada externa a {}: {} {} falló en {} ms: {}", servicio, pedido.getMethod(),
                    destino(pedido.getURI()), duracionEnMilisegundos(inicio), error.toString());
            throw error;
        }
    }

    /** Mide una duración con el reloj monotónico; no lee la hora, así que no reemplaza al Clock del dominio. */
    private static long duracionEnMilisegundos(long inicioNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicioNanos);
    }

    private static String destino(URI uri) {
        String puerto = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        return uri.getScheme() + "://" + uri.getHost() + puerto + uri.getPath();
    }
}

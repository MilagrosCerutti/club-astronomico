package ar.edu.utn.frc.club.gateway.config;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.SocketTimeoutException;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeoutException;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Traduce fallas de transporte al ProblemDetail 503 del Anexo A.4 y la decisión 0002. */
@Component
public class FallaDestinoGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(FallaDestinoGlobalFilter.class);
    private static final String TIPO = "https://club-astronomico.local/errores/servicio-no-disponible";
    private static final String DETALLE = "El servicio de destino no está disponible";

    private final ObjectMapper objectMapper;

    public FallaDestinoGlobalFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange)
                .onErrorResume(error -> esFallaDeDestino(error)
                        && !exchange.getResponse().isCommitted()
                        ? responder(exchange, error)
                        : Mono.error(error));
    }

    private static boolean esFallaDeDestino(Throwable error) {
        for (Throwable causa = error; causa != null && causa != causa.getCause(); causa = causa.getCause()) {
            if (causa instanceof WebClientRequestException || causa instanceof ConnectException
                    || causa instanceof UnknownHostException || causa instanceof SocketTimeoutException
                    || causa instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> responder(ServerWebExchange exchange, Throwable error) {
        log.warn("503 al conectar con el servicio de destino para {} {}",
                exchange.getRequest().getMethod(), exchange.getRequest().getPath(), error);

        Map<String, Object> problema = new LinkedHashMap<>();
        problema.put("type", TIPO);
        problema.put("title", "Servicio no disponible");
        problema.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        problema.put("detail", DETALLE);
        problema.put("instance", exchange.getRequest().getPath().value());
        problema.put("codigo", "SERVICIO_NO_DISPONIBLE");

        byte[] cuerpo;
        try {
            cuerpo = objectMapper.writeValueAsBytes(problema);
        } catch (JsonProcessingException errorDeSerializacion) {
            return Mono.error(errorDeSerializacion);
        }

        exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(cuerpo)));
    }
}

package ar.edu.utn.frc.club.gateway.config;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class RespuestasSeguridad implements ServerAuthenticationEntryPoint, ServerAccessDeniedHandler {

    private static final String BASE_TIPO = "https://club-astronomico.local/errores/";

    private final ObjectMapper objectMapper;

    public RespuestasSeguridad(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException error) {
        exchange.getResponse().getHeaders().set("WWW-Authenticate", "Bearer");
        return responder(exchange, HttpStatus.UNAUTHORIZED, "no-autenticado", "No autenticado",
                "NO_AUTENTICADO", "Se requiere un token válido para acceder a este recurso");
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException error) {
        return responder(exchange, HttpStatus.FORBIDDEN, "prohibido", "Acceso prohibido",
                "PROHIBIDO", "No tiene permiso para realizar esta operación");
    }

    private Mono<Void> responder(ServerWebExchange exchange, HttpStatus estado, String tipo,
            String titulo, String codigo, String detalle) {
        Map<String, Object> problema = new LinkedHashMap<>();
        problema.put("type", URI.create(BASE_TIPO + tipo).toString());
        problema.put("title", titulo);
        problema.put("status", estado.value());
        problema.put("detail", detalle);
        problema.put("instance", exchange.getRequest().getPath().value());
        problema.put("codigo", codigo);

        byte[] cuerpo;
        try {
            cuerpo = objectMapper.writeValueAsBytes(problema);
        } catch (JsonProcessingException error) {
            return Mono.error(error);
        }

        exchange.getResponse().setStatusCode(estado);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return exchange.getResponse().writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(cuerpo)));
    }
}

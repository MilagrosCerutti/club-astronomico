package ar.edu.utn.frc.club.commons.seguridad;

import java.io.IOException;
import java.util.Objects;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.commons.error.CodigosError;
import ar.edu.utn.frc.club.commons.error.Problemas;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 401 y 403 que corta el filtro de Spring Security, antes de llegar a un controller, con el mismo ProblemDetail
 * que el manejador global (plan 2.2; decisión 0011, puntos 4 a 6). Es la versión servlet de la clase del mismo
 * nombre del Gateway. Cada servicio la crea en su SeguridadConfig y la registra en exceptionHandling y en
 * oauth2ResourceServer: así cubre el pedido sin token y también el token vencido, con firma inválida o mal formado.
 * El mensaje de la excepción no va a la respuesta: diría, por ejemplo, cuándo venció el token.
 */
public class RespuestasSeguridad implements AuthenticationEntryPoint, AccessDeniedHandler {

    static final String DETALLE_NO_AUTENTICADO = "Se requiere un token válido para acceder a este recurso";
    // El mismo texto que el manejador global: el 403 sale igual lo corte el filtro o @PreAuthorize
    static final String DETALLE_PROHIBIDO = "No tiene permiso para realizar esta operación";

    private final ObjectMapper objectMapper;

    /** Recibe el ObjectMapper de Spring: con new ObjectMapper(), codigo saldría dentro de "properties". */
    public RespuestasSeguridad(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        escribir(response, Problemas.crear(HttpStatus.UNAUTHORIZED, CodigosError.NO_AUTENTICADO,
                DETALLE_NO_AUTENTICADO, request.getRequestURI()));
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        escribir(response, Problemas.crear(HttpStatus.FORBIDDEN, CodigosError.PROHIBIDO,
                DETALLE_PROHIBIDO, request.getRequestURI()));
    }

    /** Jackson escribe los bytes en UTF-8, la codificación de JSON: las tildes del detail salen bien. */
    private void escribir(HttpServletResponse response, ProblemDetail problema) throws IOException {
        response.setStatus(problema.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(objectMapper.writeValueAsBytes(problema));
    }
}

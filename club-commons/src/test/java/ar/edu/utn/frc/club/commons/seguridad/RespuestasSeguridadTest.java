package ar.edu.utn.frc.club.commons.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

class RespuestasSeguridadTest {

    // El mismo builder con el que Spring Boot arma el ObjectMapper de los servicios (como ProblemasTest)
    private final RespuestasSeguridad respuestas = new RespuestasSeguridad(Jackson2ObjectMapperBuilder.json().build());

    private final MockHttpServletRequest pedido = new MockHttpServletRequest("GET", "/api/socios/ping");
    private final MockHttpServletResponse respuesta = new MockHttpServletResponse();

    @Test
    void el401EsElProblemDetailDelAnexoA4() throws Exception {
        respuestas.commence(pedido, respuesta, new InsufficientAuthenticationException("Full authentication is required"));

        assertThat(respuesta.getStatus()).isEqualTo(401);
        assertThat(respuesta.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(respuesta.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/no-autenticado",
                  "title": "No autenticado",
                  "status": 401,
                  "detail": "Se requiere un token válido para acceder a este recurso",
                  "instance": "/api/socios/ping",
                  "codigo": "NO_AUTENTICADO"
                }
                """, respuesta.getContentAsString(StandardCharsets.UTF_8), true);
    }

    @Test
    void el403EsElProblemDetailDelAnexoA4() throws Exception {
        respuestas.handle(pedido, respuesta, new AccessDeniedException("Access Denied"));

        assertThat(respuesta.getStatus()).isEqualTo(403);
        assertThat(respuesta.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(respuesta.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isNull();
        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/prohibido",
                  "title": "Acceso prohibido",
                  "status": 403,
                  "detail": "No tiene permiso para realizar esta operación",
                  "instance": "/api/socios/ping",
                  "codigo": "PROHIBIDO"
                }
                """, respuesta.getContentAsString(StandardCharsets.UTF_8), true);
    }

    @Test
    void elMensajeDeLaExcepcionNoLlegaALaRespuesta() throws Exception {
        respuestas.commence(pedido, respuesta, new InvalidBearerTokenException("Jwt expired at 2026-10-25T12:05:00Z"));

        assertThat(respuesta.getContentAsString(StandardCharsets.UTF_8)).doesNotContain("expired");
    }
}

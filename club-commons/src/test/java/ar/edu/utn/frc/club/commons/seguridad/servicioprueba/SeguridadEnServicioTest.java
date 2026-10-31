package ar.edu.utn.frc.club.commons.seguridad.servicioprueba;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.commons.error.ManejadorGlobalErrores;

/**
 * La seguridad de un servicio por el camino real: filtro → JwtDecoder (simulado, para no depender de Keycloak)
 * → RolesRealmConverter → @PreAuthorize, con RespuestasSeguridad registrada como dice la decisión 0009 (punto 5).
 * Los cuatro casos de 401 llegan por caminos distintos dentro de Spring Security y los cuatro tienen que salir
 * con el mismo ProblemDetail.
 */
@WebMvcTest(ControladorSeguridadPrueba.class)
@Import(SeguridadDePrueba.class)
class SeguridadEnServicioTest {

    private static final String SUB_SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";

    private static final String CUERPO_401 = """
            {
              "type": "https://club-astronomico.local/errores/no-autenticado",
              "title": "No autenticado",
              "status": 401,
              "detail": "Se requiere un token válido para acceder a este recurso",
              "instance": "/prueba/socio",
              "codigo": "NO_AUTENTICADO"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationContext contexto;

    @MockitoBean
    private JwtDecoder decodificador;

    /** Token como los de Keycloak: los roles del realm en realm_access.roles, no en scope. */
    private static Jwt token(String valor, String... roles) {
        return Jwt.withTokenValue(valor)
                .header("alg", "RS256")
                .subject(SUB_SOCIO_PLENO)
                .claim("scope", "openid profile")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.parse("2026-10-25T12:00:00Z"))
                .expiresAt(Instant.parse("2026-10-25T12:05:00Z"))
                .build();
    }

    private static MockHttpServletRequestBuilder conBearer(String ruta, String valor) {
        return get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + valor);
    }

    private static String cuerpo(MvcResult resultado) throws Exception {
        return resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void esperar401(MockHttpServletRequestBuilder pedido) throws Exception {
        MvcResult resultado = mvc.perform(pedido)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();
        JSONAssert.assertEquals(CUERPO_401, cuerpo(resultado), true);
    }

    private MvcResult pedir403(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido)
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();
    }

    /** Lo rechaza anyRequest().authenticated(): responde el entry point de exceptionHandling. */
    @Test
    void sinTokenResponde401ConProblemDetail() throws Exception {
        esperar401(get("/prueba/socio"));
    }

    /** Desde acá, lo corta el filtro del Bearer: responde el entry point de oauth2ResourceServer. */
    @Test
    void conFirmaInvalidaResponde401ConProblemDetail() throws Exception {
        given(decodificador.decode("token-falso")).willThrow(new BadJwtException("Firma inválida"));

        esperar401(conBearer("/prueba/socio", "token-falso"));
    }

    /** El cuerpo literal comprueba además que "Jwt expired at..." no llega a la respuesta. */
    @Test
    void conTokenVencidoResponde401ConProblemDetail() throws Exception {
        String mensaje = "Jwt expired at 2026-10-25T12:05:00Z";
        given(decodificador.decode("token-vencido")).willThrow(
                new JwtValidationException(mensaje, List.of(new OAuth2Error("invalid_token", mensaje, null))));

        esperar401(conBearer("/prueba/socio", "token-vencido"));
    }

    /** Un Bearer con espacios no es un token: Spring lo rechaza antes de llamar al decodificador. */
    @Test
    void conEncabezadoMalFormadoResponde401ConProblemDetail() throws Exception {
        esperar401(conBearer("/prueba/socio", "token con espacios"));
    }

    /** El conversor está conectado: SOCIO sale de realm_access.roles y el nombre es el sub. */
    @Test
    void conSocioResponde200YElNombreEsElSub() throws Exception {
        given(decodificador.decode("token-socio")).willReturn(token("token-socio", "SOCIO", "VISITANTE"));

        mvc.perform(conBearer("/prueba/socio", "token-socio"))
                .andExpect(status().isOk())
                .andExpect(content().string(SUB_SOCIO_PLENO));
    }

    @Test
    void unaReglaPorUrlRespondeEl403DelFiltroConProblemDetail() throws Exception {
        given(decodificador.decode("token-socio")).willReturn(token("token-socio", "SOCIO", "VISITANTE"));

        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/prohibido",
                  "title": "Acceso prohibido",
                  "status": 403,
                  "detail": "No tiene permiso para realizar esta operación",
                  "instance": "/prueba/instructor-por-url",
                  "codigo": "PROHIBIDO"
                }
                """, cuerpo(pedir403(conBearer("/prueba/instructor-por-url", "token-socio"))), true);
    }

    /**
     * El 403 de @PreAuthorize lo responde el manejador de B; el del filtro, RespuestasSeguridad. Tienen que ser
     * iguales salvo instance (decisión 0009, punto 4): si alguien cambia el texto de uno de los dos, falla acá.
     * Para que compare dos clases distintas y no RespuestasSeguridad consigo misma, comprueba que el manejador
     * está en el contexto y que fue él quien resolvió el 403 de @PreAuthorize.
     */
    @Test
    void el403DelFiltroEsIgualAlDePreAuthorize() throws Exception {
        assertThat(contexto.getBeansOfType(ManejadorGlobalErrores.class)).hasSize(1);
        given(decodificador.decode("token-visitante")).willReturn(token("token-visitante", "VISITANTE"));

        MvcResult delManejador = pedir403(conBearer("/prueba/socio", "token-visitante"));
        MvcResult delFiltro = pedir403(conBearer("/prueba/instructor-por-url", "token-visitante"));

        // Un @ExceptionHandler resolvió la excepción de @PreAuthorize; el filtro cortó antes del controller
        assertThat(delManejador.getResolvedException()).isInstanceOf(AccessDeniedException.class);
        assertThat(delFiltro.getResolvedException()).isNull();
        assertThat(sinInstance(cuerpo(delFiltro))).isEqualTo(sinInstance(cuerpo(delManejador)));
    }

    private Map<String, Object> sinInstance(String json) throws Exception {
        Map<String, Object> problema = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() { });
        problema.remove("instance");
        return problema;
    }
}

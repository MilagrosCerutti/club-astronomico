package ar.edu.utn.frc.club.observaciones.reserva;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;

/** Plan 8.2, etapa 2: el ping protegido de ms-observaciones. Sub de los usuarios de prueba de 2.8. */
@WebMvcTest(PingController.class)
@Import(SeguridadConfig.class)
class PingControllerTest {

    private static final String SOCIO = "22222222-2222-2222-2222-222222222222";
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";

    /** El ProblemDetail de A.4 que escribe RespuestasSeguridad de commons (decisión 0011, punto 4). */
    private static final String CUERPO_401 = """
            {
              "type": "https://club-astronomico.local/errores/no-autenticado",
              "title": "No autenticado",
              "status": 401,
              "detail": "Se requiere un token válido para acceder a este recurso",
              "instance": "/api/reservas/ping",
              "codigo": "NO_AUTENTICADO"
            }
            """;

    @Autowired
    private MockMvc mvc;

    /** Estado, encabezado, tipo de contenido y el JSON completo, en modo estricto (sin campos de más). */
    private void esperar401(MockHttpServletRequestBuilder pedido) throws Exception {
        MvcResult resultado = mvc.perform(pedido)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();
        JSONAssert.assertEquals(CUERPO_401, resultado.getResponse().getContentAsString(StandardCharsets.UTF_8), true);
    }

    @Test
    void conTokenDeSocioResponde200ConElSub() throws Exception {
        mvc.perform(get("/api/reservas/ping")
                        .with(jwt().jwt(j -> j.subject(SOCIO)).authorities(new SimpleGrantedAuthority("ROLE_SOCIO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicio").value("ms-observaciones"))
                .andExpect(jsonPath("$.usuario").value(SOCIO));
    }

    /** A.5: cualquier rol; VISITANTE es el rol más chico que puede tener alguien con cuenta. */
    @Test
    void conTokenDeSoloVisitanteTambienResponde200() throws Exception {
        mvc.perform(get("/api/reservas/ping")
                        .with(jwt().jwt(j -> j.subject(VISITANTE)).authorities(new SimpleGrantedAuthority("ROLE_VISITANTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario").value(VISITANTE));
    }

    /**
     * Lo rechaza anyRequest().authenticated() y responde el entry point de exceptionHandling. Este test no detecta
     * que esa línea falte: oauth2ResourceServer registra el mismo entry point como predeterminado (documento 03 de A,
     * sección 4.5).
     */
    @Test
    void sinTokenResponde401ConProblemDetail() throws Exception {
        esperar401(get("/api/reservas/ping"));
    }

    /**
     * "basura" no es un JWT: el decodificador falla al leerlo, antes de pedirle las claves a Keycloak (no usa la red),
     * y lo corta el filtro del Bearer, que responde con el entry point de oauth2ResourceServer. Sin esa línea en
     * SeguridadConfig, el 401 sale sin cuerpo y este test falla.
     */
    @Test
    void conUnTokenMalFormadoResponde401ConProblemDetail() throws Exception {
        esperar401(get("/api/reservas/ping").header(HttpHeaders.AUTHORIZATION, "Bearer basura"));
    }
}

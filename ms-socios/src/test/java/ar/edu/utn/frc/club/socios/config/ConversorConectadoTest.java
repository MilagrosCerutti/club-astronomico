package ar.edu.utn.frc.club.socios.config;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.PingController;

/**
 * Prueba que SeguridadConfig usa de verdad el conversor de roles de commons. Los demás tests arman el usuario con
 * jwt().authorities(...) y pasan por encima del conversor: si no estuviera conectado, nadie lo notaría.
 * Acá el token pasa por el camino real: JwtDecoder (simulado, para no depender de Keycloak) → conversor →
 * @PreAuthorize. El 403 lo responde el manejador global de commons, que existe en el @WebMvcTest por la decisión 0004.
 */
@WebMvcTest(controllers = { ConversorConectadoTest.SoloSocioController.class, PingController.class })
@Import({ SeguridadConfig.class, ConversorConectadoTest.SoloSocioController.class })
class ConversorConectadoTest {

    private static final String SUB_SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decodificador;

    /**
     * Existe solo en este test. Como es una clase anidada de un test, Spring Boot no la encuentra al escanear
     * (no aparece en ArranqueTest ni en Swagger): llega a este contexto solo por el @Import.
     */
    @RestController
    public static class SoloSocioController {

        @GetMapping("/prueba/solo-socio")
        @PreAuthorize("hasRole('SOCIO')")
        public String soloSocio() {
            return "ok";
        }
    }

    /** Token como los de Keycloak: los roles del realm en realm_access.roles, no en scope. */
    private static Jwt token(String valor, Map<String, Object> claims) {
        return Jwt.withTokenValue(valor)
                .header("alg", "RS256")
                .subject(SUB_SOCIO_PLENO)
                .claim("scope", "openid profile")
                .claims(c -> c.putAll(claims))
                .issuedAt(Instant.parse("2026-10-25T12:00:00Z"))
                .expiresAt(Instant.parse("2026-10-25T12:05:00Z"))
                .build();
    }

    @Test
    void conSocioEnRealmAccessResponde200() throws Exception {
        given(decodificador.decode("token-socio")).willReturn(
                token("token-socio", Map.of("realm_access", Map.of("roles", List.of("SOCIO", "VISITANTE")))));

        mvc.perform(get("/prueba/solo-socio").header(HttpHeaders.AUTHORIZATION, "Bearer token-socio"))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    @Test
    void conSoloVisitanteEnRealmAccessResponde403() throws Exception {
        given(decodificador.decode("token-visitante")).willReturn(
                token("token-visitante", Map.of("realm_access", Map.of("roles", List.of("VISITANTE")))));

        mvc.perform(get("/prueba/solo-socio").header(HttpHeaders.AUTHORIZATION, "Bearer token-visitante"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    /** Sin conversor, Spring leería solo scope (SCOPE_openid...): ningún hasRole pasaría. */
    @Test
    void sinRealmAccessResponde403() throws Exception {
        given(decodificador.decode("token-sin-roles")).willReturn(token("token-sin-roles", Map.of()));

        mvc.perform(get("/prueba/solo-socio").header(HttpHeaders.AUTHORIZATION, "Bearer token-sin-roles"))
                .andExpect(status().isForbidden());
    }

    /**
     * El ping real con el token convertido por RolesRealmConverter. PingControllerTest usa jwt(), que se saltea
     * el conversor: este es el único test que prueba que @AuthenticationPrincipal Jwt recibe el token del
     * JwtAuthenticationToken que arma el conversor de commons, y que el usuario de la respuesta es el sub.
     * No detecta que falte el conversor (el de Spring también usa el sub como nombre): eso lo detecta
     * conSocioEnRealmAccessResponde200.
     */
    @Test
    void elPingRecibeElTokenQueArmaElConversorYDevuelveElSub() throws Exception {
        given(decodificador.decode("token-socio")).willReturn(
                token("token-socio", Map.of("realm_access", Map.of("roles", List.of("SOCIO", "VISITANTE")))));

        mvc.perform(get("/api/socios/ping").header(HttpHeaders.AUTHORIZATION, "Bearer token-socio"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicio").value("ms-socios"))
                .andExpect(jsonPath("$.usuario").value(SUB_SOCIO_PLENO));
    }
}

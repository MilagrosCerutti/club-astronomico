package ar.edu.utn.frc.club.equipamiento.config;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.Tokens;

/**
 * Prueba que SeguridadConfig usa de verdad el conversor de roles de commons (RolesRealmConverter, decisión 0011).
 * Los demás tests arman el usuario con Tokens, que pone las autoridades ROLE_* a mano y pasa por encima del
 * conversor: si no estuviera conectado, nadie lo notaría. Acá el token pasa por el camino real: JwtDecoder
 * (simulado, para no depender de Keycloak) → conversor → @PreAuthorize. Es la prueba de que el reemplazo del
 * conversor temporal quedó bien (decisión 0003, punto 6): pasó sin cambios antes y después de borrarlo.
 * Igual al ConversorConectadoTest de ms-observaciones (documento 08 de D).
 */
@WebMvcTest(controllers = ConversorConectadoTest.SoloInstructorController.class)
@Import({ SeguridadConfig.class, ConversorConectadoTest.SoloInstructorController.class })
class ConversorConectadoTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decodificador;

    /**
     * Existe solo en este test. Como es una clase anidada de un test, Spring Boot no la encuentra al escanear
     * (no aparece en ArranqueTest ni en Swagger): llega a este contexto solo por el @Import.
     * Devuelve el nombre de la autenticación, que tiene que ser el sub: DanioController lo guarda como reportadoPor.
     */
    @RestController
    public static class SoloInstructorController {

        @GetMapping("/prueba/solo-instructor")
        @PreAuthorize("hasRole('INSTRUCTOR')")
        public String soloInstructor(Principal usuario) {
            return usuario.getName();
        }
    }

    /** Token como los de Keycloak: los roles del realm en realm_access.roles, no en scope. */
    private static Jwt token(String valor, Map<String, Object> claims) {
        return Jwt.withTokenValue(valor)
                .header("alg", "RS256")
                .subject(Tokens.INSTRUCTOR)
                .claim("scope", "openid profile")
                .claims(c -> c.putAll(claims))
                .issuedAt(Instant.parse("2026-10-25T12:00:00Z"))
                .expiresAt(Instant.parse("2026-10-25T12:05:00Z"))
                .build();
    }

    @Test
    void conInstructorEnRealmAccessResponde200ConElSub() throws Exception {
        given(decodificador.decode("token-instructor")).willReturn(
                token("token-instructor", Map.of("realm_access", Map.of("roles", List.of("INSTRUCTOR", "VISITANTE")))));

        mvc.perform(get("/prueba/solo-instructor").header(HttpHeaders.AUTHORIZATION, "Bearer token-instructor"))
                .andExpect(status().isOk())
                .andExpect(content().string(Tokens.INSTRUCTOR));
    }

    @Test
    void conSoloVisitanteEnRealmAccessResponde403() throws Exception {
        given(decodificador.decode("token-visitante")).willReturn(
                token("token-visitante", Map.of("realm_access", Map.of("roles", List.of("VISITANTE")))));

        mvc.perform(get("/prueba/solo-instructor").header(HttpHeaders.AUTHORIZATION, "Bearer token-visitante"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    /** Sin conversor, Spring leería solo scope (SCOPE_openid...): ningún hasRole pasaría. */
    @Test
    void sinRealmAccessResponde403() throws Exception {
        given(decodificador.decode("token-sin-roles")).willReturn(token("token-sin-roles", Map.of()));

        mvc.perform(get("/prueba/solo-instructor").header(HttpHeaders.AUTHORIZATION, "Bearer token-sin-roles"))
                .andExpect(status().isForbidden());
    }
}

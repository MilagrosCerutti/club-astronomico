package ar.edu.utn.frc.club.observaciones.reserva;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;

/** Plan 8.2, etapa 2: el ping protegido de ms-observaciones. Sub de los usuarios de prueba de 2.8. */
@WebMvcTest(PingController.class)
@Import(SeguridadConfig.class)
class PingControllerTest {

    private static final String SOCIO = "22222222-2222-2222-2222-222222222222";
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";

    @Autowired
    private MockMvc mvc;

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

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get("/api/reservas/ping")).andExpect(status().isUnauthorized());
    }

    /** Falla al leer el token, antes de pedirle las claves a Keycloak: no usa la red. */
    @Test
    void conUnTokenMalFormadoResponde401() throws Exception {
        mvc.perform(get("/api/reservas/ping").header(HttpHeaders.AUTHORIZATION, "Bearer basura"))
                .andExpect(status().isUnauthorized());
    }
}

package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.equipamiento.config.SeguridadConfig;

@WebMvcTest(PingController.class)
@Import(SeguridadConfig.class)
class PingControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void conTokenDeCualquierRolResponde200ConElSub() throws Exception {
        mvc.perform(get("/api/equipos/ping")
                        .with(jwt().jwt(j -> j.subject("99999999-9999-9999-9999-999999999999"))
                                .authorities(new SimpleGrantedAuthority("ROLE_VISITANTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servicio").value("ms-equipamiento"))
                .andExpect(jsonPath("$.usuario").value("99999999-9999-9999-9999-999999999999"));
    }

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get("/api/equipos/ping")).andExpect(status().isUnauthorized());
    }
}

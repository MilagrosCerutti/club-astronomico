package ar.edu.utn.frc.club.equipamiento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** La aplicación completa arranca contra PostgreSQL, como en el compose. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void healthEsPublicoYDaUpConLaBase() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void swaggerEsPublico() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void pingSinTokenEs401() throws Exception {
        mvc.perform(get("/api/equipos/ping")).andExpect(status().isUnauthorized());
    }
}

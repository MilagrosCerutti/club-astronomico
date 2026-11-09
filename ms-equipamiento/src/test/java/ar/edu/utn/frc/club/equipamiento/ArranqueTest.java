package ar.edu.utn.frc.club.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.test.web.servlet.MockMvc;

/** La aplicación completa arranca contra PostgreSQL, como en el compose. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private OAuth2AuthorizedClientManager gestor;

    @Autowired
    private ClientRegistrationRepository registros;

    /** Plan 2.2: el gestor que funciona fuera de un pedido HTTP, para la tarea programada. */
    @Test
    void elGestorDeTokensEsElQueFuncionaFueraDeUnPedido() {
        assertThat(gestor).isInstanceOf(AuthorizedClientServiceOAuth2AuthorizedClientManager.class);
    }

    @Test
    void clubServicioUsaClientCredentialsContraLaUrlInternaDeKeycloak() {
        ClientRegistration clubServicio = registros.findByRegistrationId("club-servicio");

        assertThat(clubServicio.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.CLIENT_CREDENTIALS);
        assertThat(clubServicio.getClientId()).isEqualTo("club-servicio");
        assertThat(clubServicio.getProviderDetails().getTokenUri())
                .isEqualTo("http://keycloak:8080/realms/club/protocol/openid-connect/token");
    }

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

    /** Con la aplicación completa, no solo con un @WebMvcTest: el 401 sale con el ProblemDetail de commons. */
    @Test
    void pingSinTokenEs401ConProblemDetail() throws Exception {
        mvc.perform(get("/api/equipos/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }
}

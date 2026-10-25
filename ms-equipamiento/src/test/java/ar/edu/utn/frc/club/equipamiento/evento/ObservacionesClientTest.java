package ar.edu.utn.frc.club.equipamiento.evento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import ar.edu.utn.frc.club.equipamiento.config.ClienteObservacionesConfig;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

/**
 * El cliente con la configuración real (ClienteObservacionesConfig.configurar) contra un servidor
 * simulado (plan 8.1). El gestor de tokens también es simulado: el token real necesita el realm de A.
 */
@ExtendWith(MockitoExtension.class)
class ObservacionesClientTest {

    private static final String URL = "http://ms-observaciones:8083";

    @Mock
    private OAuth2AuthorizedClientManager gestor;

    private MockRestServiceServer servidor;
    private ObservacionesClient cliente;

    /** El ejemplo del Anexo A.3. */
    private static EventoPendiente eventoDelAnexo() {
        return new EventoPendiente(UUID.fromString("0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10"), 3L,
                EstadoEquipo.FUERA_DE_SERVICIO, MotivoEventoEquipo.DANIO, Instant.parse("2026-10-30T23:40:00Z"));
    }

    @BeforeEach
    void armarCliente() {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak:8080/realms/club/protocol/openid-connect/token")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token-de-servicio",
                Instant.parse("2026-10-30T23:40:00Z"), Instant.parse("2026-10-30T23:45:00Z"));
        when(gestor.authorize(any())).thenReturn(new OAuth2AuthorizedClient(registro, "club-servicio", token));

        RestClient.Builder builder = ClienteObservacionesConfig.configurar(RestClient.builder(), gestor, URL);
        servidor = MockRestServiceServer.bindTo(builder).build();
        cliente = new ObservacionesClient(builder.build());
    }

    @Test
    void mandaElJsonDeA3ConElTokenDeServicio() {
        servidor.expect(requestTo(URL + "/internal/eventos/equipos-no-operativos"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer token-de-servicio"))
                .andExpect(content().json("""
                        {
                          "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10",
                          "equipoId": 3,
                          "estadoNuevo": "FUERA_DE_SERVICIO",
                          "motivo": "DANIO",
                          "ocurridoEn": "2026-10-30T23:40:00Z"
                        }
                        """, true))
                .andRespond(withStatus(HttpStatus.ACCEPTED));

        assertThatNoException().isThrownBy(() -> cliente.avisar(eventoDelAnexo()));
        servidor.verify();
    }

    /** Sin pedido HTTP ni usuaria (como en la tarea programada), el token se pide para club-servicio. */
    @Test
    void elTokenSePideSiempreParaClubServicio() {
        servidor.expect(requestTo(URL + "/internal/eventos/equipos-no-operativos"))
                .andRespond(withStatus(HttpStatus.ACCEPTED));

        cliente.avisar(eventoDelAnexo());

        ArgumentCaptor<OAuth2AuthorizeRequest> pedido = ArgumentCaptor.forClass(OAuth2AuthorizeRequest.class);
        verify(gestor).authorize(pedido.capture());
        assertThat(pedido.getValue().getClientRegistrationId()).isEqualTo("club-servicio");
    }

    @Test
    void unErrorDeMsObservacionesSeInformaComoExcepcion() {
        servidor.expect(requestTo(URL + "/internal/eventos/equipos-no-operativos"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> cliente.avisar(eventoDelAnexo())).isInstanceOf(HttpServerErrorException.class);
    }
}

package ar.edu.utn.frc.club.observaciones.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Plan 2.2 y decisión 0006: qué token lleva cada llamada interna. Usa la misma configuración que los beans
 * (ClientesHttpConfig.configurar) con un servidor simulado y un gestor de tokens falso (sin Keycloak).
 */
class TokenInterceptorTest {

    private static final String SOCIOS = "http://ms-socios:8081";
    private static final String EQUIPAMIENTO = "http://ms-equipamiento:8082";
    private static final String TOKEN_PERSONA = "token-persona";
    private static final String TOKEN_SERVICIO = "token-servicio";

    private OAuth2AuthorizedClientManager gestor;
    private RestClient clienteSocios;
    private RestClient clienteEquipamiento;
    private MockRestServiceServer servidorSocios;
    private MockRestServiceServer servidorEquipamiento;

    @BeforeEach
    void armarClientes() {
        gestor = mock(OAuth2AuthorizedClientManager.class);
        when(gestor.authorize(any())).thenReturn(clienteAutorizado());

        RestClient.Builder socios = ClientesHttpConfig.configurar(RestClient.builder(), gestor, SOCIOS);
        servidorSocios = MockRestServiceServer.bindTo(socios).build();
        clienteSocios = socios.build();

        RestClient.Builder equipamiento = ClientesHttpConfig.configurar(RestClient.builder(), gestor, EQUIPAMIENTO);
        servidorEquipamiento = MockRestServiceServer.bindTo(equipamiento).build();
        clienteEquipamiento = equipamiento.build();
    }

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    /** Los seis endpoints de A.3 dentro del pedido de una persona: las consultas reenvían su token. */
    @ParameterizedTest(name = "{0} {1}{2} → {3}")
    @CsvSource({
            "GET,  socios,       /internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad?habilitacion=BASICA, persona",
            "POST, socios,       /internal/socios/22222222-2222-2222-2222-222222222222/inasistencias,                    servicio",
            "GET,  equipamiento, /internal/equipos/3,                                                                    persona",
            "GET,  equipamiento, /internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO,              persona",
            "POST, equipamiento, /internal/equipos/3/horas,                                                              servicio",
            "POST, equipamiento, /internal/equipos/3/danios,                                                             servicio"
    })
    void conUnaPersonaAutenticadaSoloLasConsultasLlevanSuToken(String metodo, String servicio, String ruta,
                                                              String tokenEsperado) {
        autenticarPersona();

        llamarYVerificar(HttpMethod.valueOf(metodo), servicio, ruta,
                tokenEsperado.equals("persona") ? TOKEN_PERSONA : TOKEN_SERVICIO);
    }

    /** Los mismos seis sin persona (tarea programada): todos con el token de servicio. */
    @ParameterizedTest(name = "{0} {1}{2}")
    @CsvSource({
            "GET,  socios,       /internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad?habilitacion=BASICA",
            "POST, socios,       /internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
            "GET,  equipamiento, /internal/equipos/3",
            "GET,  equipamiento, /internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO",
            "POST, equipamiento, /internal/equipos/3/horas",
            "POST, equipamiento, /internal/equipos/3/danios"
    })
    void sinPersonaTodasLasLlamadasLlevanElTokenDeServicio(String metodo, String servicio, String ruta) {
        llamarYVerificar(HttpMethod.valueOf(metodo), servicio, ruta, TOKEN_SERVICIO);
    }

    @Test
    void unaConsultaConPersonaNoPideTokenDeServicio() {
        autenticarPersona();

        llamarYVerificar(HttpMethod.GET, "equipamiento", "/internal/equipos/3", TOKEN_PERSONA);

        verifyNoInteractions(gestor);
    }

    /** El token de servicio se pide para club-servicio y siempre con el mismo dueño, haya o no una persona. */
    @Test
    void elTokenDeServicioSePideParaClubServicioConUnDuenoFijo() {
        autenticarPersona();

        llamarYVerificar(HttpMethod.POST, "equipamiento", "/internal/equipos/3/horas", TOKEN_SERVICIO);

        ArgumentCaptor<OAuth2AuthorizeRequest> pedido = ArgumentCaptor.forClass(OAuth2AuthorizeRequest.class);
        verify(gestor).authorize(pedido.capture());
        assertThat(pedido.getValue().getClientRegistrationId()).isEqualTo("club-servicio");
        assertThat(pedido.getValue().getPrincipal().getName()).isEqualTo("ms-observaciones");
    }

    private void llamarYVerificar(HttpMethod metodo, String servicio, String ruta, String tokenEsperado) {
        boolean esSocios = servicio.equals("socios");
        MockRestServiceServer servidor = esSocios ? servidorSocios : servidorEquipamiento;
        RestClient cliente = esSocios ? clienteSocios : clienteEquipamiento;

        servidor.expect(requestTo((esSocios ? SOCIOS : EQUIPAMIENTO) + ruta))
                .andExpect(method(metodo))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenEsperado))
                .andRespond(withSuccess());

        RestClient.RequestBodySpec pedido = cliente.method(metodo).uri(ruta);
        if (metodo == HttpMethod.POST) {
            pedido.contentType(MediaType.APPLICATION_JSON).body("{}");
        }
        pedido.retrieve().toBodilessEntity();

        servidor.verify();
    }

    private static void autenticarPersona() {
        Jwt jwt = Jwt.withTokenValue(TOKEN_PERSONA)
                .header("alg", "none")
                .subject("22222222-2222-2222-2222-222222222222")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private static OAuth2AuthorizedClient clienteAutorizado() {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak:8080/realms/club/protocol/openid-connect/token")
                .build();
        Instant ahora = Instant.parse("2026-11-10T21:00:00Z");
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, TOKEN_SERVICIO,
                ahora, ahora.plusSeconds(300));
        return new OAuth2AuthorizedClient(registro, "ms-observaciones", token);
    }
}

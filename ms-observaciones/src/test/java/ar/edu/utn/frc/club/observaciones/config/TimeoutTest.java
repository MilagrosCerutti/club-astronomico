package ar.edu.utn.frc.club.observaciones.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Plan 2.1: timeouts de 3 s, contra un servidor HTTP real (MockRestServiceServer no puede simular una espera).
 * Cubre las dos salidas de ms-observaciones: la llamada a otro servicio y el pedido del token de club-servicio a
 * Keycloak (decisión 0006, punto 9), que Spring Security hace con su propio cliente.
 */
class TimeoutTest {

    private static final String TOKEN_COLGADO = "/colgado/protocol/openid-connect/token";
    private static final String TOKEN_OK = "/realms/club/protocol/openid-connect/token";

    /**
     * Decisión 0022: el mínimo prueba que se esperó el timeout entero; el máximo deja margen para una máquina lenta
     * (una corrida tardó 5,14 s) y sigue por debajo de los 10 s en que el servidor de prueba se libera.
     */
    private static final Duration MAXIMO = Duration.ofSeconds(9);

    private HttpServer servidor;
    private ExecutorService hilos;
    private final CountDownLatch liberar = new CountDownLatch(1);
    private final AtomicReference<String> cuerpoDelPedidoDeToken = new AtomicReference<>();

    @BeforeEach
    void levantarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/internal", this::noContestar);
        servidor.createContext(TOKEN_COLGADO, this::noContestar);
        servidor.createContext(TOKEN_OK, this::responderToken);
        hilos = Executors.newCachedThreadPool();
        servidor.setExecutor(hilos);
        servidor.start();
    }

    @AfterEach
    void apagarServidor() {
        SecurityContextHolder.clearContext();
        liberar.countDown();
        servidor.stop(0);
        hilos.shutdownNow();
    }

    /** El GET va con una persona autenticada: reenvía su token y no hace falta el de servicio. */
    @Test
    void siElServicioNoContestaLaLlamadaFallaALosTresSegundos() {
        Jwt jwt = Jwt.withTokenValue("token-persona").header("alg", "none").subject("socio").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        RestClient cliente = ClientesHttpConfig.configurar(RestClient.builder(),
                mock(OAuth2AuthorizedClientManager.class), base()).build();

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> cliente.get().uri("/internal/equipos/3").retrieve().toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasCauseInstanceOf(SocketTimeoutException.class);

        assertThat(desde(inicio)).isGreaterThanOrEqualTo(ClientesHttpConfig.TIMEOUT).isLessThan(MAXIMO);
    }

    /**
     * Sin la fábrica de 3 s en el pedido del token, la llamada espera hasta que el servidor de prueba se libera
     * (10 s) y el test falla por el tiempo. Con Keycloak de verdad, esperaría para siempre.
     */
    @Test
    void siKeycloakNoContestaElPedidoDelTokenFallaALosTresSegundos() {
        OAuth2AuthorizedClientManager gestor = gestorContra(base() + TOKEN_COLGADO);

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> gestor.authorize(pedidoDeToken()))
                .isInstanceOf(OAuth2AuthorizationException.class)
                .hasRootCauseInstanceOf(SocketTimeoutException.class);

        assertThat(desde(inicio)).isGreaterThanOrEqualTo(ClientesHttpConfig.TIMEOUT).isLessThan(MAXIMO);
    }

    /** El cliente propio sigue leyendo bien la respuesta de Keycloak y manda el pedido de client credentials. */
    @Test
    void elPedidoDelTokenLeeLaRespuestaDeKeycloak() {
        OAuth2AuthorizedClientManager gestor = gestorContra(base() + TOKEN_OK);

        OAuth2AuthorizedClient autorizado = gestor.authorize(pedidoDeToken());

        assertThat(autorizado.getAccessToken().getTokenValue()).isEqualTo("token-servicio");
        assertThat(cuerpoDelPedidoDeToken.get()).contains("grant_type=client_credentials");
    }

    private void noContestar(HttpExchange intercambio) throws IOException {
        try {
            liberar.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        intercambio.sendResponseHeaders(200, -1);
        intercambio.close();
    }

    private void responderToken(HttpExchange intercambio) throws IOException {
        cuerpoDelPedidoDeToken.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] token = "{ \"access_token\": \"token-servicio\", \"token_type\": \"Bearer\", \"expires_in\": 300 }"
                .getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(200, token.length);
        intercambio.getResponseBody().write(token);
        intercambio.close();
    }

    /** El gestor real de ClientesHttpConfig, con un registro que apunta al servidor local. */
    private static OAuth2AuthorizedClientManager gestorContra(String tokenUri) {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .clientSecret("secreto-de-prueba")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(tokenUri)
                .build();
        InMemoryClientRegistrationRepository registros = new InMemoryClientRegistrationRepository(registro);
        return new ClientesHttpConfig().gestorClientesServicio(registros,
                new InMemoryOAuth2AuthorizedClientService(registros));
    }

    private static OAuth2AuthorizeRequest pedidoDeToken() {
        return OAuth2AuthorizeRequest.withClientRegistrationId("club-servicio").principal("ms-observaciones").build();
    }

    private String base() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    private static Duration desde(long inicio) {
        return Duration.ofNanos(System.nanoTime() - inicio);
    }
}

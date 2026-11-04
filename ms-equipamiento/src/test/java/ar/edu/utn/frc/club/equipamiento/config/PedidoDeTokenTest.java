package ar.edu.utn.frc.club.equipamiento.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Plan 2.1 y decisión 0003, punto 9: el pedido del token de club-servicio a Keycloak también tiene timeout de 3 s.
 * Contra un servidor HTTP real que hace de Keycloak (MockRestServiceServer no puede simular una espera).
 */
class PedidoDeTokenTest {

    private static final String TOKEN_COLGADO = "/colgado/protocol/openid-connect/token";
    private static final String TOKEN_OK = "/realms/club/protocol/openid-connect/token";

    /**
     * Decisión 0022: el mínimo prueba que se esperó el timeout entero; el máximo deja margen para una máquina lenta
     * y sigue por debajo de los 10 s en que el servidor de prueba se libera.
     */
    private static final Duration MAXIMO = Duration.ofSeconds(9);

    private HttpServer servidor;
    private ExecutorService hilos;
    private final CountDownLatch liberar = new CountDownLatch(1);
    private final AtomicReference<String> cuerpoDelPedido = new AtomicReference<>();

    @BeforeEach
    void levantarKeycloakDePrueba() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext(TOKEN_COLGADO, this::noContestar);
        servidor.createContext(TOKEN_OK, this::responderToken);
        hilos = Executors.newCachedThreadPool();
        servidor.setExecutor(hilos);
        servidor.start();
    }

    @AfterEach
    void apagarServidor() {
        liberar.countDown();
        servidor.stop(0);
        hilos.shutdownNow();
    }

    /**
     * Sin la fábrica de 3 s en el pedido del token, la llamada espera hasta que el servidor de prueba se libera
     * (10 s) y el test falla por el tiempo. Con Keycloak de verdad, la tarea de eventos esperaría para siempre.
     */
    @Test
    void siKeycloakNoContestaElPedidoDelTokenFallaALosTresSegundos() {
        OAuth2AuthorizedClientManager gestor = gestorContra(base() + TOKEN_COLGADO);

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> gestor.authorize(pedidoDeToken()))
                .isInstanceOf(OAuth2AuthorizationException.class)
                .hasRootCauseInstanceOf(SocketTimeoutException.class);
        Duration espera = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(espera).isGreaterThanOrEqualTo(ClienteObservacionesConfig.TIMEOUT).isLessThan(MAXIMO);
    }

    /** El cliente propio sigue leyendo bien la respuesta de Keycloak y manda el pedido de client credentials. */
    @Test
    void elPedidoDelTokenLeeLaRespuestaDeKeycloak() {
        OAuth2AuthorizedClientManager gestor = gestorContra(base() + TOKEN_OK);

        OAuth2AuthorizedClient autorizado = gestor.authorize(pedidoDeToken());

        assertThat(autorizado.getAccessToken().getTokenValue()).isEqualTo("token-de-servicio");
        assertThat(cuerpoDelPedido.get()).contains("grant_type=client_credentials");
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
        cuerpoDelPedido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] token = "{ \"access_token\": \"token-de-servicio\", \"token_type\": \"Bearer\", \"expires_in\": 300 }"
                .getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(200, token.length);
        intercambio.getResponseBody().write(token);
        intercambio.close();
    }

    /** El gestor real de ClienteObservacionesConfig, con un registro que apunta al servidor local. */
    private static OAuth2AuthorizedClientManager gestorContra(String tokenUri) {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .clientSecret("secreto-de-prueba")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(tokenUri)
                .build();
        InMemoryClientRegistrationRepository registros = new InMemoryClientRegistrationRepository(registro);
        return new ClienteObservacionesConfig().gestorClientesServicio(registros,
                new InMemoryOAuth2AuthorizedClientService(registros));
    }

    private static OAuth2AuthorizeRequest pedidoDeToken() {
        return OAuth2AuthorizeRequest.withClientRegistrationId("club-servicio").principal("ms-equipamiento").build();
    }

    private String base() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }
}

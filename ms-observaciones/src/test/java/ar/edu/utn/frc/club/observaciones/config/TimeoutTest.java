package ar.edu.utn.frc.club.observaciones.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

/**
 * Plan 2.1: timeout de lectura de 3 s, contra un servidor HTTP real que no contesta (MockRestServiceServer
 * no puede simular una espera). El GET va con una persona autenticada, así reenvía su token y no hace
 * falta Keycloak para el de servicio.
 */
class TimeoutTest {

    private HttpServer servidor;
    private ExecutorService hilos;
    private final CountDownLatch liberar = new CountDownLatch(1);

    @BeforeEach
    void levantarServidorQueNoContesta() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            try {
                liberar.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            intercambio.sendResponseHeaders(200, -1);
            intercambio.close();
        });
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

    @Test
    void siElServicioNoContestaLaLlamadaFallaALosTresSegundos() {
        Jwt jwt = Jwt.withTokenValue("token-persona").header("alg", "none").subject("socio").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        String url = "http://localhost:" + servidor.getAddress().getPort();
        RestClient cliente = ClientesHttpConfig.configurar(RestClient.builder(),
                mock(OAuth2AuthorizedClientManager.class), url).build();

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> cliente.get().uri("/internal/equipos/3").retrieve().toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class)
                .hasCauseInstanceOf(SocketTimeoutException.class);
        Duration espera = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(espera).isBetween(Duration.ofMillis(2_500), Duration.ofMillis(4_500));
    }
}

package ar.edu.utn.frc.club.gateway;

import java.io.IOException;
import java.net.ServerSocket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ GatewayIntegrationTest.DecodificadorDePrueba.class, GatewayIntegrationTest.DestinosDePrueba.class })
class GatewayIntegrationTest {

    private static final String EMISOR = "http://localhost:8180/realms/club";
    private static final KeyPair CLAVES = crearClaves();
    private static final KeyPair CLAVES_AJENAS = crearClaves();
    private static final DisposableServer SOCIOS = destinoDePrueba("socios");
    private static final DisposableServer EQUIPAMIENTO = destinoDePrueba("equipamiento");
    private static final DisposableServer OBSERVACIONES = destinoDePrueba("observaciones");
    private static final int PUERTO_DESTINO_CERRADO = puertoCerrado();

    private static DisposableServer destinoDePrueba(String nombre) {
        return HttpServer.create()
            .host("127.0.0.1")
            .port(0)
            .handle((pedido, respuesta) -> respuesta
                    .header("X-Destino-Prueba", nombre)
                    .header("X-Authorization-Prueba", pedido.requestHeaders().get("Authorization"))
                    .sendString(Mono.just(pedido.uri())))
            .bindNow();
    }

    private static int puertoCerrado() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException error) {
            throw new IllegalStateException("No se pudo reservar un puerto de prueba", error);
        }
    }

    @LocalServerPort
    private int puerto;

    @DynamicPropertySource
    static void apuntarRutasAlDestinoDePrueba(DynamicPropertyRegistry propiedades) {
        propiedades.add("GATEWAY_SOCIOS_URL", () -> "http://127.0.0.1:" + SOCIOS.port());
        propiedades.add("GATEWAY_EQUIPAMIENTO_URL", () -> "http://127.0.0.1:" + EQUIPAMIENTO.port());
        propiedades.add("GATEWAY_OBSERVACIONES_URL", () -> "http://127.0.0.1:" + OBSERVACIONES.port());
    }

    @AfterAll
    static void cerrarDestino() {
        SOCIOS.disposeNow();
        EQUIPAMIENTO.disposeNow();
        OBSERVACIONES.disposeNow();
    }

    private WebTestClient cliente() {
        return WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + puerto)
                .build();
    }

    @ParameterizedTest
    @CsvSource({
            "/api/socios/42,socios",
            "/api/habilitaciones/42,socios",
            "/api/equipos/3,equipamiento",
            "/api/reservas/7,observaciones",
            "/api/catalogo/objetos,observaciones",
            "/api/noches/9,observaciones"
    })
    void enrutaLosSeisPrefijosSinCambiarLaRuta(String ruta, String destino) {
        String jwt = token(CLAVES, Instant.now().plusSeconds(600));
        cliente().get().uri(ruta + "?origen=prueba")
                .headers(cabeceras -> cabeceras.setBearerAuth(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Destino-Prueba", destino)
                .expectHeader().valueEquals("X-Authorization-Prueba", "Bearer " + jwt)
                .expectBody(String.class).isEqualTo(ruta + "?origen=prueba");
    }

    @Test
    void sinTokenRespondeProblemDetail401() {
        cliente().get().uri("/api/equipos/3")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().json("""
                        {"type":"https://club-astronomico.local/errores/no-autenticado",
                         "title":"No autenticado","status":401,
                         "detail":"Se requiere un token válido para acceder a este recurso",
                         "instance":"/api/equipos/3","codigo":"NO_AUTENTICADO"}
                        """, true);
    }

    @Test
    void destinoCaidoRespondeProblemDetail503() {
        cliente().get().uri("/pruebas/destino-caido")
                .headers(cabeceras -> cabeceras.setBearerAuth(token(CLAVES, Instant.now().plusSeconds(600))))
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().json("""
                        {"type":"https://club-astronomico.local/errores/servicio-no-disponible",
                         "title":"Servicio no disponible","status":503,
                         "detail":"El servicio de destino no está disponible",
                         "instance":"/pruebas/destino-caido","codigo":"SERVICIO_NO_DISPONIBLE"}
                        """, true);
    }

    @Test
    void tokenVencidoResponde401() {
        cliente().get().uri("/api/equipos/3")
                .headers(cabeceras -> cabeceras.setBearerAuth(token(CLAVES, Instant.now().minusSeconds(60))))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO");
    }

    @Test
    void firmaAjenaResponde401() {
        cliente().get().uri("/api/equipos/3")
                .headers(cabeceras -> cabeceras.setBearerAuth(token(CLAVES_AJENAS, Instant.now().plusSeconds(600))))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO");
    }

    @Test
    void emisorAjenoResponde401() {
        cliente().get().uri("/api/equipos/3")
                .headers(cabeceras -> cabeceras.setBearerAuth(
                        token(CLAVES, Instant.now().plusSeconds(600), "http://otro-emisor/realms/club")))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.codigo").isEqualTo("NO_AUTENTICADO");
    }

    @Test
    void rutaInternaNoSeEnrutaConTokenValido() {
        cliente().post().uri("/internal/eventos/equipos-no-operativos")
                .headers(cabeceras -> cabeceras.setBearerAuth(token(CLAVES, Instant.now().plusSeconds(600))))
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void healthEsPublico() {
        cliente().get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    private static KeyPair crearClaves() {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
            generador.initialize(2048);
            return generador.generateKeyPair();
        } catch (Exception error) {
            throw new IllegalStateException("No se pudieron generar las claves de prueba", error);
        }
    }

    private static String token(KeyPair claves, Instant vencimiento) {
        return token(claves, vencimiento, EMISOR);
    }

    private static String token(KeyPair claves, Instant vencimiento, String emisor) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(emisor)
                    .subject("socio.pleno")
                    .issueTime(Date.from(Instant.now().minusSeconds(120)))
                    .expirationTime(Date.from(vencimiento))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) claves.getPrivate()));
            return jwt.serialize();
        } catch (Exception error) {
            throw new IllegalStateException("No se pudo firmar el token de prueba", error);
        }
    }

    @TestConfiguration
    static class DecodificadorDePrueba {

        @Bean
        @Primary
        ReactiveJwtDecoder jwtDecoder() {
            NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                    .withPublicKey((RSAPublicKey) CLAVES.getPublic())
                    .build();
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMISOR));
            return decoder;
        }
    }

    @TestConfiguration
    static class DestinosDePrueba {

        @Bean
        RouteLocator rutaAUnDestinoCaido(RouteLocatorBuilder builder) {
            return builder.routes()
                    .route("destino-caido", ruta -> ruta.path("/pruebas/destino-caido")
                            .uri("http://127.0.0.1:" + PUERTO_DESTINO_CERRADO))
                    .build();
        }
    }
}

package ar.edu.utn.frc.club.equipamiento.evento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.autoconfigure.observation.ObservationAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.observation.web.client.HttpClientObservationsAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.tracing.BraveAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.tracing.MicrometerTracingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import ar.edu.utn.frc.club.equipamiento.config.ClienteObservacionesConfig;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Tracer;

/**
 * Decisión 0025 (V9): el aviso de eventos manda el header traceparent, así ms-observaciones sigue con el mismo
 * traceId. Usa el RestClient.Builder que arma Spring Boot con tracing (las mismas autoconfiguraciones que en el
 * servicio) y la configuración real del cliente (ClienteObservacionesConfig.configurar), contra un servidor
 * simulado. No es un @SpringBootTest porque ahí Spring Boot apaga el tracing en los tests.
 */
class ObservacionesClientTrazaTest {

    private static final String URL = "http://ms-observaciones:8083";

    /** traceparent de W3C: versión 00, traceId de 32 hex, spanId de 16 hex y 01 = muestreado. */
    private static final String TRACEPARENT = "00-[0-9a-f]{32}-[0-9a-f]{16}-01";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObservationAutoConfiguration.class,
                    BraveAutoConfiguration.class, MicrometerTracingAutoConfiguration.class,
                    JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
                    RestClientAutoConfiguration.class, HttpClientObservationsAutoConfiguration.class))
            .withPropertyValues("management.tracing.sampling.probability=1.0");

    private static EventoPendiente eventoDelAnexo() {
        return new EventoPendiente(UUID.fromString("0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10"), 3L,
                EstadoEquipo.FUERA_DE_SERVICIO, MotivoEventoEquipo.DANIO, Instant.parse("2026-10-30T23:40:00Z"));
    }

    private static OAuth2AuthorizedClientManager gestorConToken() {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak:8080/realms/club/protocol/openid-connect/token")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token-de-servicio",
                Instant.parse("2026-10-30T23:40:00Z"), Instant.parse("2026-10-30T23:45:00Z"));
        OAuth2AuthorizedClientManager gestor = mock(OAuth2AuthorizedClientManager.class);
        when(gestor.authorize(any())).thenReturn(new OAuth2AuthorizedClient(registro, "club-servicio", token));
        return gestor;
    }

    /**
     * Como en ReintentoEventosTarea: Spring Boot abre una observación por cada ejecución del @Scheduled, y el aviso
     * sale dentro de ella. El traceparent tiene que llevar el traceId de esa ejecución.
     */
    @Test
    void elAvisoLlevaElTraceIdDeLaEjecucionEnCurso() {
        contexto.run(ctx -> {
            AtomicReference<String> traceparent = new AtomicReference<>();
            ObservacionesClient cliente = clienteQueGuarda(ctx.getBean(RestClient.Builder.class), traceparent);
            Tracer tracer = ctx.getBean(Tracer.class);
            AtomicReference<String> traceIdDeLaTarea = new AtomicReference<>();

            Observation.createNotStarted("tasks.scheduled.execution", ctx.getBean(ObservationRegistry.class))
                    .observe(() -> {
                        traceIdDeLaTarea.set(tracer.currentSpan().context().traceId());
                        cliente.avisar(eventoDelAnexo());
                    });

            assertThat(traceparent.get()).matches(TRACEPARENT);
            assertThat(traceparent.get()).startsWith("00-" + traceIdDeLaTarea.get() + "-");
        });
    }

    /** Sin nada en curso, el cliente arranca una traza nueva: el header sale igual. */
    @Test
    void sinTrazaEnCursoElAvisoArrancaUnaNueva() {
        contexto.run(ctx -> {
            AtomicReference<String> traceparent = new AtomicReference<>();
            clienteQueGuarda(ctx.getBean(RestClient.Builder.class), traceparent).avisar(eventoDelAnexo());

            assertThat(traceparent.get()).matches(TRACEPARENT);
        });
    }

    /**
     * Contraprueba: con RestClient.builder() (sin pasar por Spring Boot) no hay header. Es lo que pasaría si
     * alguien armara el cliente así, y lo que muestra que el header lo pone el builder autoconfigurado.
     */
    @Test
    void conUnBuilderArmadoAManoNoHayTraceparent() {
        AtomicReference<String> traceparent = new AtomicReference<>("sin pedido");
        clienteQueGuarda(RestClient.builder(), traceparent).avisar(eventoDelAnexo());

        assertThat(traceparent.get()).isNull();
    }

    /** El cliente con la configuración real, y un servidor simulado que guarda el traceparent que recibe. */
    private static ObservacionesClient clienteQueGuarda(RestClient.Builder builder,
                                                        AtomicReference<String> traceparent) {
        RestClient.Builder configurado = ClienteObservacionesConfig.configurar(builder, gestorConToken(), URL);
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(configurado).build();
        servidor.expect(requestTo(URL + ObservacionesClient.RUTA))
                .andExpect(pedido -> traceparent.set(pedido.getHeaders().getFirst("traceparent")))
                .andRespond(withStatus(HttpStatus.ACCEPTED));
        return new ObservacionesClient(configurado.build());
    }
}

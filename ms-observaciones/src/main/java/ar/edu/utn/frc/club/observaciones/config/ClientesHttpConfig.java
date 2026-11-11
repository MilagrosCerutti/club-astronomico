package ar.edu.utn.frc.club.observaciones.config;

import java.time.Duration;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.registry.EntryAddedEvent;
import io.github.resilience4j.core.registry.EntryRemovedEvent;
import io.github.resilience4j.core.registry.EntryReplacedEvent;
import io.github.resilience4j.core.registry.RegistryEventConsumer;

/**
 * Clientes HTTP hacia ms-socios y ms-equipamiento (plan 2.1 y 2.2, dueña B). Los usan SociosClient (A) y
 * EquipamientoClient (B): inyectan RestClient clienteSocios o clienteEquipamiento y no manejan tokens.
 * Reintentos y circuit breaker: @Retry y @CircuitBreaker en cada cliente, con las instancias de clientes.yml.
 */
@Configuration
public class ClientesHttpConfig {

    private static final Logger log = LoggerFactory.getLogger(ClientesHttpConfig.class);

    static final Duration TIMEOUT = Duration.ofSeconds(3);

    /** Las instancias de clientes.yml. Las de C (horizons, openmeteo, en factibilidad.yml) no se tocan. */
    static final Set<String> CIRCUITOS = Set.of("socios", "equipamiento");

    /**
     * Una línea INFO en cada cambio de estado del circuito (documento 09 de B, 4.7). Sin esto el circuito no deja
     * rastro: el actuator expone solo health, y un 503 rápido hay que deducirlo por el tiempo. Resilience4j suma este
     * bean a su registro y lo llama al crear cada instancia, antes de la primera llamada.
     */
    @Bean
    public RegistryEventConsumer<CircuitBreaker> cambiosDeEstadoDelCircuito() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<CircuitBreaker> evento) {
                CircuitBreaker circuito = evento.getAddedEntry();
                if (CIRCUITOS.contains(circuito.getName())) {
                    circuito.getEventPublisher().onStateTransition(cambio -> log.info("Circuito {}: {} -> {}",
                            cambio.getCircuitBreakerName(), cambio.getStateTransition().getFromState(),
                            cambio.getStateTransition().getToState()));
                }
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<CircuitBreaker> evento) {
            }

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<CircuitBreaker> evento) {
            }
        };
    }

    /**
     * Plan 2.2: AuthorizedClientServiceOAuth2AuthorizedClientManager y no DefaultOAuth2AuthorizedClientManager.
     * El Default guarda el token en la sesión del pedido HTTP actual, y en una tarea programada no hay
     * pedido: falla. Este lo guarda en un OAuth2AuthorizedClientService (en memoria) y lo reutiliza hasta
     * que vence; recién ahí pide uno nuevo a Keycloak con client credentials.
     */
    @Bean
    public OAuth2AuthorizedClientManager gestorClientesServicio(ClientRegistrationRepository registros,
                                                                OAuth2AuthorizedClientService clientesAutorizados) {
        AuthorizedClientServiceOAuth2AuthorizedClientManager gestor =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registros, clientesAutorizados);
        gestor.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(c -> c.accessTokenResponseClient(pedidoDeToken()))
                .build());
        return gestor;
    }

    /**
     * El pedido del token a Keycloak, con los mismos timeouts de 3 s (plan 2.1; decisión 0006, punto 9). Sin esto,
     * Spring Security lo pide con un RestTemplate propio sin timeouts, y un Keycloak que acepta la conexión pero no
     * contesta deja la llamada esperando para siempre. Los conversores y el manejador de errores son los mismos que
     * arma RestClientClientCredentialsTokenResponseClient por defecto: solo se agrega la fábrica.
     */
    static RestClientClientCredentialsTokenResponseClient pedidoDeToken() {
        RestClient keycloak = RestClient.builder()
                .requestFactory(fabricaConTimeouts())
                .messageConverters(conversores -> {
                    conversores.clear();
                    conversores.add(new FormHttpMessageConverter());
                    conversores.add(new OAuth2AccessTokenResponseHttpMessageConverter());
                })
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build();
        RestClientClientCredentialsTokenResponseClient pedido = new RestClientClientCredentialsTokenResponseClient();
        pedido.setRestClient(keycloak);
        return pedido;
    }

    /** RestClient.Builder de Spring Boot es prototype: cada bean recibe uno nuevo y no se pisan la URL base. */
    @Bean
    public RestClient clienteSocios(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor,
                                    @Value("${clientes.socios.url}") String url) {
        return configurar(builder, gestor, url).build();
    }

    @Bean
    public RestClient clienteEquipamiento(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor,
                                          @Value("${clientes.equipamiento.url}") String url) {
        return configurar(builder, gestor, url).build();
    }

    /**
     * Separado de los @Bean para que los tests apliquen la misma configuración y después enganchen su
     * servidor simulado (MockRestServiceServer reemplaza la fábrica de pedidos, así que va al final).
     */
    public static RestClient.Builder configurar(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor,
                                                String url) {
        return builder.baseUrl(url).requestFactory(fabricaConTimeouts()).requestInterceptor(new TokenInterceptor(gestor));
    }

    /** Timeouts en el cliente (plan 2.1): con un cliente síncrono, TimeLimiter no libera el hilo. */
    static SimpleClientHttpRequestFactory fabricaConTimeouts() {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT);
        fabrica.setReadTimeout(TIMEOUT);
        return fabrica;
    }
}

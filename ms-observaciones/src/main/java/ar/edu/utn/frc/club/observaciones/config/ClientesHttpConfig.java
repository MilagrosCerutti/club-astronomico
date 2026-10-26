package ar.edu.utn.frc.club.observaciones.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/**
 * Clientes HTTP hacia ms-socios y ms-equipamiento (plan 2.1 y 2.2, dueña B). Los usan SociosClient (A) y
 * EquipamientoClient (B): inyectan RestClient clienteSocios o clienteEquipamiento y no manejan tokens.
 * Reintentos y circuit breaker: @Retry y @CircuitBreaker en cada cliente, con las instancias de clientes.yml.
 */
@Configuration
public class ClientesHttpConfig {

    static final Duration TIMEOUT = Duration.ofSeconds(3);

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
        gestor.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
        return gestor;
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
        // Timeouts en el cliente (plan 2.1): con un cliente síncrono, TimeLimiter no libera el hilo
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT);
        fabrica.setReadTimeout(TIMEOUT);

        return builder.baseUrl(url).requestFactory(fabrica).requestInterceptor(new TokenInterceptor(gestor));
    }
}

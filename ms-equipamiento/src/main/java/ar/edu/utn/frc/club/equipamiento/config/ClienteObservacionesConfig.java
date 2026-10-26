package ar.edu.utn.frc.club.equipamiento.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

/**
 * Cliente HTTP hacia ms-observaciones para el aviso de eventos (proceso C, paso 5). Lo usa solo la tarea
 * programada, que no tiene pedido HTTP ni usuaria: siempre va con el token de club-servicio (plan 2.2).
 */
@Configuration
@EnableScheduling
public class ClienteObservacionesConfig {

    static final String REGISTRO = "club-servicio";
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
        gestor.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(c -> c.accessTokenResponseClient(pedidoDeToken()))
                .build());
        return gestor;
    }

    /**
     * El pedido del token a Keycloak, con los mismos timeouts de 3 s (plan 2.1; decisión 0003, punto 9). Sin esto,
     * Spring Security lo pide con un RestTemplate propio sin timeouts, y un Keycloak que acepta la conexión pero no
     * contesta deja la tarea de eventos esperando para siempre. Los conversores y el manejador de errores son los
     * mismos que arma RestClientClientCredentialsTokenResponseClient por defecto: solo se agrega la fábrica.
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

    @Bean
    public RestClient clienteObservaciones(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor,
                                           @Value("${clientes.observaciones.url}") String url) {
        return configurar(builder, gestor, url).build();
    }

    /**
     * Separado del @Bean para que los tests apliquen la misma configuración y después enganchen su
     * servidor simulado (MockRestServiceServer reemplaza la fábrica de pedidos, así que va al final).
     */
    public static RestClient.Builder configurar(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor,
                                         String url) {
        // Pide (o reutiliza) el token de club-servicio y lo agrega como "Authorization: Bearer ..."
        OAuth2ClientHttpRequestInterceptor token = new OAuth2ClientHttpRequestInterceptor(gestor);
        token.setClientRegistrationIdResolver(pedido -> REGISTRO);

        return builder.baseUrl(url).requestFactory(fabricaConTimeouts()).requestInterceptor(token);
    }

    /** Timeouts en el cliente (plan 2.1): sin ellos, un ms-observaciones o un Keycloak colgado frena la tarea para siempre. */
    static SimpleClientHttpRequestFactory fabricaConTimeouts() {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT);
        fabrica.setReadTimeout(TIMEOUT);
        return fabrica;
    }
}

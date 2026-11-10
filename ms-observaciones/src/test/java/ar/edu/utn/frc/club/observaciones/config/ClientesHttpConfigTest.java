package ar.edu.utn.frc.club.observaciones.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.client.OAuth2ClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;

/**
 * clientes.yml tal como lo carga la aplicación (application.yml lo importa): registro de club-servicio,
 * URLs, beans de ClientesHttpConfig y valores de Resilience4j del Anexo A.7. Sin base de datos ni web:
 * solo las autoconfiguraciones que usan los clientes.
 */
@SpringBootTest(classes = ClientesHttpConfig.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ExtendWith(OutputCaptureExtension.class)
@ImportAutoConfiguration({ RestClientAutoConfiguration.class, OAuth2ClientAutoConfiguration.class,
        RetryAutoConfiguration.class, CircuitBreakerAutoConfiguration.class })
class ClientesHttpConfigTest {

    @Autowired
    private ApplicationContext contexto;

    @Autowired
    private Environment entorno;

    @Autowired
    private ClientRegistrationRepository registros;

    @Autowired
    private RetryRegistry reintentos;

    @Autowired
    private CircuitBreakerRegistry circuitos;

    /** Plan 2.2: client credentials contra club-servicio, con el token-uri de la red interna. */
    @Test
    void elRegistroDeClubServicioUsaClientCredentialsPorLaRedInterna() {
        ClientRegistration registro = registros.findByRegistrationId("club-servicio");

        assertThat(registro.getClientId()).isEqualTo("club-servicio");
        assertThat(registro.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.CLIENT_CREDENTIALS);
        assertThat(registro.getProviderDetails().getTokenUri())
                .isEqualTo("http://keycloak:8080/realms/club/protocol/openid-connect/token");
    }

    /** Plan 2.2: el gestor que funciona fuera de un pedido HTTP (tareas programadas). */
    @Test
    void elGestorDeTokensEsElQueFuncionaSinPedidoHttp() {
        assertThat(contexto.getBean(OAuth2AuthorizedClientManager.class))
                .isInstanceOf(AuthorizedClientServiceOAuth2AuthorizedClientManager.class);
    }

    /** Decisión 0006: un RestClient por servicio, con su URL base (puertos del plan 2.3). */
    @Test
    void hayUnClientePorServicioConSuUrl() {
        assertThat(contexto.getBeansOfType(RestClient.class)).containsOnlyKeys("clienteSocios", "clienteEquipamiento");
        assertThat(entorno.getProperty("clientes.socios.url")).isEqualTo("http://ms-socios:8081");
        assertThat(entorno.getProperty("clientes.equipamiento.url")).isEqualTo("http://ms-equipamiento:8082");
    }

    /** A.7: 4 intentos con esperas de 0,5 s, 1 s y 2 s. */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void elReintentoTieneLosValoresDeA7(String instancia) {
        RetryConfig config = reintentos.retry(instancia).getRetryConfig();

        assertThat(config.getMaxAttempts()).isEqualTo(4);
        assertThat(config.getIntervalBiFunction().apply(1, null)).isEqualTo(500L);
        assertThat(config.getIntervalBiFunction().apply(2, null)).isEqualTo(1_000L);
        assertThat(config.getIntervalBiFunction().apply(3, null)).isEqualTo(2_000L);
    }

    /** A.7 y decisión 0006: se reintentan las caídas; no los 4xx ni el circuito abierto. */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void seReintentanLasCaidasYNoLos4xxNiElCircuitoAbierto(String instancia) {
        RetryConfig config = reintentos.retry(instancia).getRetryConfig();
        CircuitBreaker circuito = circuitos.circuitBreaker(instancia);

        assertThat(config.getExceptionPredicate().test(new ResourceAccessException("timeout"))).isTrue();
        assertThat(config.getExceptionPredicate().test(
                new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE))).isTrue();
        assertThat(config.getExceptionPredicate().test(new HttpClientErrorException(HttpStatus.NOT_FOUND))).isFalse();
        assertThat(config.getExceptionPredicate().test(new HttpClientErrorException(HttpStatus.CONFLICT))).isFalse();
        assertThat(config.getExceptionPredicate().test(
                CallNotPermittedException.createCallNotPermittedException(circuito))).isFalse();
    }

    /** A.7: ventana de 10 llamadas, se abre con 50% de fallas y queda abierto 30 s. */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void elCircuitoTieneLosValoresDeA7(String instancia) {
        CircuitBreakerConfig config = circuitos.circuitBreaker(instancia).getCircuitBreakerConfig();

        assertThat(config.getSlidingWindowSize()).isEqualTo(10);
        assertThat(config.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(config.getWaitIntervalFunctionInOpenState().apply(1))
                .isEqualTo(Duration.ofSeconds(30).toMillis());
    }

    /**
     * Valores límite de A.7, con un circuito nuevo armado con la configuración cargada (así no se toca el de
     * la instancia). minimumNumberOfCalls queda en su valor por defecto (100), pero con una ventana por
     * cantidad de llamadas Resilience4j lo limita al tamaño de la ventana: decide a partir de 10 llamadas.
     */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void elCircuitoSeAbreConCincoFallasDeDiezYNoAntesDeDiezLlamadas(String instancia) {
        CircuitBreakerConfig config = circuitos.circuitBreaker(instancia).getCircuitBreakerConfig();
        RuntimeException caida = new ResourceAccessException("timeout");

        CircuitBreaker nueveFallas = CircuitBreaker.of("nueve-fallas", config);
        for (int i = 0; i < 9; i++) {
            nueveFallas.onError(0, TimeUnit.MILLISECONDS, caida);
        }
        assertThat(nueveFallas.getState()).isEqualTo(CircuitBreaker.State.CLOSED);

        CircuitBreaker mitad = CircuitBreaker.of("mitad", config);
        for (int i = 0; i < 5; i++) {
            mitad.onSuccess(0, TimeUnit.MILLISECONDS);
        }
        for (int i = 0; i < 4; i++) {
            mitad.onError(0, TimeUnit.MILLISECONDS, caida);
        }
        assertThat(mitad.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        mitad.onError(0, TimeUnit.MILLISECONDS, caida);
        assertThat(mitad.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    /**
     * Documento 09 de B, 4.7: el cambio de estado sale en el log, para mostrar que el circuito se abrió y que se
     * recuperó. Se usa la instancia real (la que reciben los clientes) y al final se la vuelve a CLOSED con reset(),
     * que no es un cambio de estado y no escribe la línea, para no dejarla abierta para los demás tests.
     */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void cadaCambioDeEstadoDelCircuitoSaleEnElLog(String instancia, CapturedOutput salida) {
        CircuitBreaker circuito = circuitos.circuitBreaker(instancia);
        try {
            for (int i = 0; i < 10; i++) {
                circuito.onError(0, TimeUnit.MILLISECONDS, new ResourceAccessException("timeout"));
            }
            circuito.transitionToHalfOpenState();

            assertThat(salida).contains("Circuito " + instancia + ": CLOSED -> OPEN")
                    .contains("Circuito " + instancia + ": OPEN -> HALF_OPEN");
        } finally {
            circuito.reset();
        }
    }

    /** Solo las dos instancias de clientes.yml: las de C (factibilidad.yml) quedan como estaban. */
    @Test
    void unCircuitoQueNoEsDeLosClientesNoEscribe(CapturedOutput salida) {
        CircuitBreaker otro = circuitos.circuitBreaker("otro-circuito");

        otro.transitionToOpenState();

        assertThat(salida).doesNotContain("Circuito otro-circuito");
    }

    /** Decisión 0006: un 4xx es una respuesta, no una caída; no cuenta para abrir el circuito. */
    @ParameterizedTest
    @ValueSource(strings = { "socios", "equipamiento" })
    void losErrores4xxNoCuentanParaAbrirElCircuito(String instancia) {
        CircuitBreakerConfig config = circuitos.circuitBreaker(instancia).getCircuitBreakerConfig();

        assertThat(config.getIgnoreExceptionPredicate().test(new HttpClientErrorException(HttpStatus.NOT_FOUND)))
                .isTrue();
        assertThat(config.getIgnoreExceptionPredicate().test(new ResourceAccessException("timeout"))).isFalse();
    }
}

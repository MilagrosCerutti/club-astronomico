package ar.edu.utn.frc.club.observaciones.externo.horizons;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;

/** Comprueba los parámetros reales que importa application.yml, sin consultar a JPL. */
@SpringBootTest(classes = HorizonsConfig.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ImportAutoConfiguration({ RestClientAutoConfiguration.class, RetryAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class })
class HorizonsConfigTest {
    @Autowired private RestClient horizonsRestClient;
    @Autowired private RetryRegistry reintentos;
    @Autowired private CircuitBreakerRegistry circuitos;

    @Test
    void configuraClientePublicoYReintentosDeA7() {
        assertThat(horizonsRestClient).isNotNull();
        var config = reintentos.retry("horizons").getRetryConfig();
        assertThat(config.getMaxAttempts()).isEqualTo(4);
        assertThat(config.getIntervalBiFunction().apply(1, null)).isEqualTo(500L);
        assertThat(config.getIntervalBiFunction().apply(2, null)).isEqualTo(1_000L);
        assertThat(config.getIntervalBiFunction().apply(3, null)).isEqualTo(2_000L);
        assertThat(config.getExceptionPredicate().test(new ResourceAccessException("timeout"))).isTrue();
        assertThat(config.getExceptionPredicate().test(
                new HttpClientErrorException(HttpStatus.BAD_REQUEST))).isFalse();
    }

    @Test
    void circuitoUsaVentanaDiezUmbralCincuentaYEsperaTreintaSegundos() {
        var config = circuitos.circuitBreaker("horizons").getCircuitBreakerConfig();
        assertThat(config.getSlidingWindowSize()).isEqualTo(10);
        assertThat(config.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(config.getWaitIntervalFunctionInOpenState().apply(1))
                .isEqualTo(Duration.ofSeconds(30).toMillis());
        assertThat(config.getIgnoreExceptionPredicate().test(
                new HttpClientErrorException(HttpStatus.BAD_REQUEST))).isTrue();
    }
}

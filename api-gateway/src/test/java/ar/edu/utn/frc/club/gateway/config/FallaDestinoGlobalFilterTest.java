package ar.edu.utn.frc.club.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.PortUnreachableException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Prueba el filtro sin levantar el Gateway: la cadena falla con el error que se quiera y se mira qué responde.
 * Un reinicio de contenedor no siempre produce el mismo error de red, así que cada uno se prueba por separado.
 */
class FallaDestinoGlobalFilterTest {

    private final FallaDestinoGlobalFilter filtro = new FallaDestinoGlobalFilter(new ObjectMapper());

    static java.util.stream.Stream<Throwable> fallasDeTransporte() {
        return java.util.stream.Stream.of(
                new ConnectException("Connection refused"),
                new NoRouteToHostException("No route to host"),
                new PortUnreachableException("Port unreachable"),
                new UnknownHostException("ms-observaciones"),
                new SocketTimeoutException("Read timed out"),
                new TimeoutException("Timeout"));
    }

    @ParameterizedTest
    @MethodSource("fallasDeTransporte")
    void unaFallaDeTransporteSeTraduceA503ConProblemDetail(Throwable falla) {
        MockServerWebExchange intercambio = intercambio();

        filtro.filter(intercambio, cadenaQueFallaCon(falla)).block();

        assertThat(intercambio.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(intercambio.getResponse().getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(intercambio.getResponse().getBodyAsString().block())
                .contains("\"codigo\":\"SERVICIO_NO_DISPONIBLE\"")
                .contains("\"status\":503")
                .contains("\"instance\":\"/api/reservas\"");
    }

    @Test
    void unaFallaDeTransporteEnvueltaEnOtraExcepcionTambienSeTraduce() {
        MockServerWebExchange intercambio = intercambio();
        RuntimeException envuelta = new RuntimeException("falló el reenvío", new NoRouteToHostException("No route to host"));

        filtro.filter(intercambio, cadenaQueFallaCon(envuelta)).block();

        assertThat(intercambio.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void unErrorQueNoEsDeTransporteNoSeDisfrazaDe503() {
        MockServerWebExchange intercambio = intercambio();

        assertThatThrownBy(() -> filtro.filter(intercambio, cadenaQueFallaCon(new IllegalStateException("bug"))).block())
                .isInstanceOf(IllegalStateException.class);
        assertThat(intercambio.getResponse().getStatusCode()).isNull();
    }

    private static MockServerWebExchange intercambio() {
        return MockServerWebExchange.from(MockServerHttpRequest.get("/api/reservas").build());
    }

    private static GatewayFilterChain cadenaQueFallaCon(Throwable falla) {
        return intercambio -> Mono.error(falla);
    }
}

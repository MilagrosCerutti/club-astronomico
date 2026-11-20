package ar.edu.utn.frc.club.observaciones.externo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class RegistroLlamadasExternasTest {
    private static final String URL = "https://ssd.jpl.nasa.gov/api/horizons.api";

    private final Logger logger = (Logger) LoggerFactory.getLogger(RegistroLlamadasExternas.class);
    private final ListAppender<ILoggingEvent> registro = new ListAppender<>();
    private RestClient.Builder builder;
    private MockRestServiceServer servidor;

    @BeforeEach
    void preparar() {
        registro.start();
        logger.addAppender(registro);
        builder = RestClient.builder().baseUrl(URL).requestInterceptor(new RegistroLlamadasExternas("Horizons"));
        servidor = MockRestServiceServer.bindTo(builder).build();
    }

    @AfterEach
    void limpiar() {
        logger.detachAppender(registro);
    }

    @Test
    void unaRespuestaExitosaSeRegistraEnInfoConEstadoYDuracionSinParametros() {
        servidor.expect(requestTo(URL + "?SITE_COORD=-58.38,-34.60"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        builder.build().get().uri(URL + "?SITE_COORD=-58.38,-34.60").retrieve().body(String.class);

        List<ILoggingEvent> eventos = registro.list;
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).getLevel()).isEqualTo(Level.INFO);
        assertThat(eventos.get(0).getFormattedMessage())
                .contains("Horizons", "GET", "https://ssd.jpl.nasa.gov/api/horizons.api", "respondió 200", " ms")
                .doesNotContain("SITE_COORD", "-58.38");
    }

    @Test
    void unaRespuestaDeErrorSeRegistraEnWarnConSuEstado() {
        servidor.expect(requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> builder.build().get().uri(URL).retrieve().body(String.class))
                .isInstanceOf(HttpServerErrorException.class);

        assertThat(registro.list).hasSize(1);
        assertThat(registro.list.get(0).getLevel()).isEqualTo(Level.WARN);
        assertThat(registro.list.get(0).getFormattedMessage()).contains("respondió 500");
    }

    @Test
    void unaFallaDeConexionSeRegistraEnWarnYSePropaga() {
        servidor.expect(requestTo(URL)).andRespond(request -> {
            throw new IOException("sin conexión");
        });

        assertThatThrownBy(() -> builder.build().get().uri(URL).retrieve().body(String.class))
                .isInstanceOf(ResourceAccessException.class);

        assertThat(registro.list).hasSize(1);
        assertThat(registro.list.get(0).getLevel()).isEqualTo(Level.WARN);
        assertThat(registro.list.get(0).getFormattedMessage()).contains("falló", "sin conexión");
    }
}

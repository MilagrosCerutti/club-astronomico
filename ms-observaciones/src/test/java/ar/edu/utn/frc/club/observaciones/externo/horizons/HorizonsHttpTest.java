package ar.edu.utn.frc.club.observaciones.externo.horizons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HorizonsHttpTest {
    @Test
    void enviaCoordenadasEnOrdenLongitudLatitudYAltitudEnKilometros() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://ssd.jpl.nasa.gov/api/horizons.api");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(request -> verificarPedido(request.getURI()))
                .andRespond(withSuccess("{\"result\":\"ok\"}", MediaType.APPLICATION_JSON));

        String cuerpo = new HorizonsHttp(builder.build()).consultar("499",
                new CoordenadasSitio(-34.6037, -58.3816, 250),
                Instant.parse("2026-10-20T08:30:00Z"), Instant.parse("2026-10-20T09:00:00Z"), 30);

        assertThat(cuerpo).contains("ok");
        servidor.verify();
    }

    private void verificarPedido(URI uri) {
        assertThat(uri.toString()).startsWith("https://ssd.jpl.nasa.gov/api/horizons.api?");
        String parametros = URLDecoder.decode(uri.getRawQuery(), StandardCharsets.UTF_8);
        assertThat(parametros).contains("COMMAND=").contains("499");
        assertThat(parametros).contains("CENTER=").contains("coord@399");
        assertThat(parametros).contains("SITE_COORD=").contains("-58.381600").contains("-34.603700")
                .contains("0.2500");
        assertThat(parametros).contains("START_TIME=").contains("2026-10-20").contains("08:30");
        assertThat(parametros).contains("STOP_TIME=").contains("09:00");
        assertThat(parametros).contains("QUANTITIES=").contains("CSV_FORMAT=YES");
    }
}

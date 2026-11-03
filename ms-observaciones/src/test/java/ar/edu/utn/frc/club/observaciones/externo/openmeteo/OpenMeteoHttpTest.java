package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;

class OpenMeteoHttpTest {
    @Test
    void solicitaLasTresVariablesEnUtcYEnKmh() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.open-meteo.com/v1/forecast");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(request -> verificarPedido(request.getURI()))
                .andRespond(withSuccess("{\"hourly\":{}}", MediaType.APPLICATION_JSON));

        String respuesta = new OpenMeteoHttp(builder.build(), parametros()).consultar(
                new CoordenadasSitio(-34.6037, -58.3816, 25));

        assertThat(respuesta).contains("hourly");
        servidor.verify();
    }

    private static FactibilidadProperties parametros() {
        return new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85),
                30, new FactibilidadProperties.Cache(60), 16);
    }

    private static void verificarPedido(URI uri) {
        assertThat(uri.getPath()).isEqualTo("/v1/forecast");
        String parametros = URLDecoder.decode(uri.getRawQuery(), StandardCharsets.UTF_8);
        assertThat(parametros).contains("latitude=-34.6037", "longitude=-58.3816")
                .contains("hourly=cloud_cover,wind_speed_10m,relative_humidity_2m")
                .contains("timezone=GMT", "wind_speed_unit=kmh", "forecast_days=16");
    }
}

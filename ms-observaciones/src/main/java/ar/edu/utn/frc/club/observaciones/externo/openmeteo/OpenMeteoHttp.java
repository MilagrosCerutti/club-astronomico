package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/** Único componente que conoce los parámetros y nombres JSON de Open-Meteo. */
@Component
@Profile("!fake")
public class OpenMeteoHttp {
    private static final Logger LOG = LoggerFactory.getLogger(OpenMeteoHttp.class);
    private final RestClient cliente;
    private final FactibilidadProperties parametros;

    public OpenMeteoHttp(@Qualifier("openMeteoRestClient") RestClient cliente, FactibilidadProperties parametros) {
        this.cliente = cliente;
        this.parametros = parametros;
    }

    @Retry(name = "openmeteo")
    @CircuitBreaker(name = "openmeteo")
    public String consultar(CoordenadasSitio sitio) {
        LOG.debug("Consulta externa a Open-Meteo: latitud={}, longitud={}", sitio.latitud(), sitio.longitud());
        return cliente.get()
                .uri(builder -> builder
                        .queryParam("latitude", sitio.latitud())
                        .queryParam("longitude", sitio.longitud())
                        .queryParam("hourly", "cloud_cover,wind_speed_10m,relative_humidity_2m")
                        .queryParam("wind_speed_unit", "kmh")
                        .queryParam("timezone", "GMT")
                        .queryParam("forecast_days", parametros.pronosticoAlcanceDias())
                        .build())
                .retrieve()
                .body(String.class);
    }
}

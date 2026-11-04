package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import ar.edu.utn.frc.club.observaciones.externo.cache.CacheConfig;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;

@SpringJUnitConfig(classes = { OpenMeteoClient.class, OpenMeteoParser.class, CacheConfig.class,
        OpenMeteoClientTest.Beans.class })
@TestPropertySource(properties = "factibilidad.cache.pronostico-minutos=60")
class OpenMeteoClientTest {
    private static final CoordenadasSitio SITIO = new CoordenadasSitio(-34.6037, -58.3816, 0);
    private static final String JSON = """
            {"hourly":{"time":["2026-10-20T01:00"],"cloud_cover":[1],
            "wind_speed_10m":[9.9],"relative_humidity_2m":[87]}}
            """;
    @Autowired private OpenMeteoClient cliente;
    @Autowired private OpenMeteoHttp http;
    @Autowired private CacheManager cacheManager;

    @BeforeEach
    void limpiar() {
        reset(http);
        cacheManager.getCache("pronostico").clear();
    }

    @Test
    void conservaElPronosticoUnaHoraPorCoordenadas() {
        when(http.consultar(SITIO)).thenReturn(JSON);
        CoordenadasSitio mismoLugarOtraAltitud = new CoordenadasSitio(-34.6037, -58.3816, 100);

        List<MuestraClima> primera = cliente.pronostico(SITIO);
        List<MuestraClima> segunda = cliente.pronostico(mismoLugarOtraAltitud);

        assertThat(primera).isEqualTo(segunda).hasSize(1);
        verify(http, times(1)).consultar(SITIO);
        var vencimiento = ((CaffeineCache) cacheManager.getCache("pronostico")).getNativeCache()
                .policy().expireAfterWrite().orElseThrow();
        assertThat(vencimiento.getExpiresAfter(TimeUnit.MILLISECONDS)).isBetween(3_599_000L, 3_600_000L);
    }

    @Test
    void conservaEntradasSeparadasParaSitiosConCoordenadasDistintas() {
        CoordenadasSitio otroSitio = new CoordenadasSitio(-31.4167, -64.1833, 400);
        when(http.consultar(SITIO)).thenReturn(JSON);
        when(http.consultar(otroSitio)).thenReturn(JSON);

        cliente.pronostico(SITIO);
        cliente.pronostico(otroSitio);

        verify(http).consultar(SITIO);
        verify(http).consultar(otroSitio);
        assertThat(((CaffeineCache) cacheManager.getCache("pronostico")).getNativeCache().estimatedSize())
                .isEqualTo(2);
    }

    @Configuration
    static class Beans {
        @Bean OpenMeteoHttp openMeteoHttp() { return mock(OpenMeteoHttp.class); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
        @Bean FactibilidadProperties factibilidadProperties() {
            return new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                    new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85),
                    30, new FactibilidadProperties.Cache(60), 16);
        }
    }
}

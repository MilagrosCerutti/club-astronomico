package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Ticker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import ar.edu.utn.frc.club.observaciones.externo.cache.CacheConfig;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;

@SpringJUnitConfig(classes = { OpenMeteoClient.class, OpenMeteoParser.class, CacheConfig.class,
        OpenMeteoClientTest.Beans.class })
class OpenMeteoClientTest {
    private static final CoordenadasSitio SITIO = new CoordenadasSitio(-34.6037, -58.3816, 0);
    private static final String JSON = """
            {"hourly":{"time":["2026-10-20T01:00"],"cloud_cover":[1],
            "wind_speed_10m":[9.9],"relative_humidity_2m":[87]}}
            """;
    @Autowired private OpenMeteoClient cliente;
    @Autowired private OpenMeteoHttp http;
    @Autowired private CacheManager cacheManager;
    @Autowired private RelojCache relojCache;

    @BeforeEach
    void limpiar() {
        reset(http);
        cacheManager.getCache("pronostico").clear();
        relojCache.reiniciar();
    }

    @Test
    void venceElPronosticoTrasElTiempoConfigurado() {
        when(http.consultar(SITIO)).thenReturn(JSON);
        List<MuestraClima> primera = cliente.pronostico(SITIO);
        relojCache.avanzar(Duration.ofMinutes(44));
        assertThat(cliente.pronostico(SITIO)).isEqualTo(primera);
        verify(http, times(1)).consultar(SITIO);

        relojCache.avanzar(Duration.ofMinutes(1));
        cliente.pronostico(SITIO);
        verify(http, times(2)).consultar(SITIO);
    }

    @Test
    void conservaEntradasSeparadasParaSitiosConCoordenadasDistintas() {
        CoordenadasSitio mismaLatitudOtraLongitud = new CoordenadasSitio(-34.6037, -64.1833, 400);
        CoordenadasSitio otraLatitudMismaLongitud = new CoordenadasSitio(-31.4167, -58.3816, 400);
        when(http.consultar(SITIO)).thenReturn(JSON);
        when(http.consultar(mismaLatitudOtraLongitud)).thenReturn(JSON);
        when(http.consultar(otraLatitudMismaLongitud)).thenReturn(JSON);

        cliente.pronostico(SITIO);
        cliente.pronostico(mismaLatitudOtraLongitud);
        cliente.pronostico(otraLatitudMismaLongitud);

        verify(http).consultar(SITIO);
        verify(http).consultar(mismaLatitudOtraLongitud);
        verify(http).consultar(otraLatitudMismaLongitud);
        assertThat(((CaffeineCache) cacheManager.getCache("pronostico")).getNativeCache().estimatedSize())
                .isEqualTo(3);
    }

    @Configuration
    static class Beans {
        @Bean OpenMeteoHttp openMeteoHttp() { return mock(OpenMeteoHttp.class); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
        @Bean @Primary RelojCache relojCache() { return new RelojCache(); }
        @Bean FactibilidadProperties factibilidadProperties() {
            return new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                    new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85),
                    30, new FactibilidadProperties.Cache(45), 16);
        }
    }

    static class RelojCache implements Ticker {
        private final AtomicLong nanosegundos = new AtomicLong();
        @Override public long read() { return nanosegundos.get(); }
        void avanzar(Duration duracion) { nanosegundos.addAndGet(duracion.toNanos()); }
        void reiniciar() { nanosegundos.set(0); }
    }
}

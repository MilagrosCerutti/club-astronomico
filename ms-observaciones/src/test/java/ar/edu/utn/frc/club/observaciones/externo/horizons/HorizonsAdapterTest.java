package ar.edu.utn.frc.club.observaciones.externo.horizons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.externo.cache.CacheConfig;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;

@SpringJUnitConfig(classes = { HorizonsAdapter.class, CacheConfig.class, HorizonsAdapterTest.Beans.class })
@TestPropertySource(properties = "factibilidad.cache.pronostico-minutos=60")
class HorizonsAdapterTest {
    private static final Instant INICIO = Instant.parse("2026-10-20T08:30:00Z");
    private static final Instant FIN = Instant.parse("2026-10-20T09:00:00Z");
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("uuuu-MMM-dd HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC);
    private static final CoordenadasSitio SITIO = new CoordenadasSitio(-34.6037, -58.3816, 0);

    @Autowired private ProveedorEfemerides proveedor;
    @Autowired private HorizonsHttp http;
    @Autowired private CacheManager cacheManager;

    @BeforeEach
    void limpiar() {
        reset(http);
        cacheManager.getCache("efemerides").clear();
    }

    @Test
    void conservaLaRespuestaPorLosCincoArgumentos() throws IOException {
        when(http.consultar("499", SITIO, INICIO, FIN, 30)).thenReturn(fixture("marte.json"));

        assertThat(proveedor.posiciones("499", SITIO, INICIO, FIN, 30)).hasSize(2);
        assertThat(proveedor.posiciones("499", new CoordenadasSitio(-34.6037, -58.3816, 0),
                INICIO, FIN, 30)).hasSize(2);

        verify(http, times(1)).consultar("499", SITIO, INICIO, FIN, 30);
        assertThat(cacheManager.getCache("efemerides"))
                .isInstanceOf(CaffeineCache.class);
        CaffeineCache efemerides = (CaffeineCache) cacheManager.getCache("efemerides");
        CaffeineCache pronostico = (CaffeineCache) cacheManager.getCache("pronostico");
        assertThat(efemerides.getNativeCache().policy().expireAfterWrite()).isEmpty();
        var vencimientoPronostico = pronostico.getNativeCache().policy().expireAfterWrite().orElseThrow();
        assertThat(vencimientoPronostico.getExpiresAfter(TimeUnit.MINUTES)).isEqualTo(60);
    }

    @Test
    void cadaArgumentoFormaParteDeLaClaveDeCache() throws IOException {
        when(http.consultar(anyString(), any(CoordenadasSitio.class), any(Instant.class),
                any(Instant.class), anyInt())).thenAnswer(pedido -> tablaPara(
                        pedido.getArgument(2), pedido.getArgument(3), pedido.getArgument(4)));

        proveedor.posiciones("499", SITIO, INICIO, FIN, 30);
        proveedor.posiciones("301", SITIO, INICIO, FIN, 30);
        proveedor.posiciones("499", new CoordenadasSitio(-34.60, -58.38, 0), INICIO, FIN, 30);
        proveedor.posiciones("499", SITIO, INICIO.plusSeconds(60), FIN, 30);
        proveedor.posiciones("499", SITIO, INICIO, FIN.plusSeconds(60), 30);
        proveedor.posiciones("499", SITIO, INICIO, FIN, 15);

        verify(http, times(6)).consultar(anyString(), any(CoordenadasSitio.class), any(Instant.class),
                any(Instant.class), anyInt());
    }

    @Test
    void unaRespuestaMalaNoSeGuardaEnCache() throws IOException {
        when(http.consultar("499", SITIO, INICIO, FIN, 30))
                .thenReturn("{\"result\":\"sin tabla\"}", fixture("marte.json"));

        assertThatThrownBy(() -> proveedor.posiciones("499", SITIO, INICIO, FIN, 30))
                .isInstanceOf(ErrorRespuestaExterna.class);
        assertThat(proveedor.posiciones("499", SITIO, INICIO, FIN, 30)).hasSize(2);
        verify(http, times(2)).consultar("499", SITIO, INICIO, FIN, 30);
    }

    @Test
    void unaRespuestaQueOmiteUnaMuestraNoSeGuardaEnCache() throws IOException {
        String respuestaIncompleta = "{\"result\":\"$$SOE\\n2026-Oct-20 08:30, , , 1, 2, 3,\\n$$EOE\"}";
        when(http.consultar("499", SITIO, INICIO, FIN, 30))
                .thenReturn(respuestaIncompleta, fixture("marte.json"));

        assertThatThrownBy(() -> proveedor.posiciones("499", SITIO, INICIO, FIN, 30))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("omitió una muestra");
        assertThat(proveedor.posiciones("499", SITIO, INICIO, FIN, 30)).hasSize(2);

        verify(http, times(2)).consultar("499", SITIO, INICIO, FIN, 30);
    }

    @Test
    void rechazaUnIntervaloOUnPasoInvalidos() {
        assertThatThrownBy(() -> proveedor.posiciones("499", SITIO, FIN, INICIO, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> proveedor.posiciones("499", SITIO, INICIO, FIN, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> proveedor.posiciones("499", SITIO, INICIO.plusSeconds(1), FIN, 30))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Arma una respuesta de Horizons con una fila por cada muestra que el adaptador va a exigir. */
    private static String tablaPara(Instant inicio, Instant fin, int pasoMinutos) {
        StringBuilder filas = new StringBuilder();
        for (Instant muestra : new FranjaHoraria(inicio, fin).muestras(Duration.ofMinutes(pasoMinutos))) {
            filas.append(' ').append(FECHA.format(muestra)).append(",N, , 40.060658, 26.177192, 89.74740,\\n");
        }
        return "{\"result\":\"$$SOE\\n" + filas + "$$EOE\\n\"}";
    }

    private static String fixture(String archivo) throws IOException {
        try (var entrada = HorizonsAdapterTest.class.getResourceAsStream("/horizons/" + archivo)) {
            if (entrada == null) {
                throw new IOException("Fixture no encontrado: " + archivo);
            }
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Configuration
    static class Beans {
        @Bean HorizonsHttp horizonsHttp() { return mock(HorizonsHttp.class); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
        @Bean FactibilidadProperties factibilidadProperties() {
            return new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                    new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85),
                    30, new FactibilidadProperties.Cache(60), 16);
        }
    }
}

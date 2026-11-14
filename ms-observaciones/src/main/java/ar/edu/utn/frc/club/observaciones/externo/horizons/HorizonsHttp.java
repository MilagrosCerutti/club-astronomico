package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

/** La única clase que conoce los parámetros HTTP propios de JPL Horizons. */
@Component
@Profile("!fake")
public class HorizonsHttp {
    private static final Logger LOG = LoggerFactory.getLogger(HorizonsHttp.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
            .withZone(ZoneOffset.UTC);
    private final RestClient cliente;

    public HorizonsHttp(@Qualifier("horizonsRestClient") RestClient cliente) {
        this.cliente = cliente;
    }

    @Retry(name = "horizons")
    @CircuitBreaker(name = "horizons")
    public String consultar(String comando, CoordenadasSitio sitio, Instant inicio, Instant fin, int pasoMinutos) {
        String sitioHorizons = String.format(Locale.ROOT, "'%.6f,%.6f,%.4f'",
                sitio.longitud(), sitio.latitud(), sitio.altitudMetros() / 1000.0);
        LOG.debug("Consulta externa a Horizons: comando={}, período={}–{}, paso={} min",
                comando, inicio, fin, pasoMinutos);
        return cliente.get()
                .uri(builder -> builder
                        .queryParam("format", "json")
                        .queryParam("COMMAND", "'" + comando + "'")
                        .queryParam("OBJ_DATA", "NO")
                        .queryParam("MAKE_EPHEM", "YES")
                        .queryParam("EPHEM_TYPE", "OBSERVER")
                        .queryParam("CENTER", "'coord@399'")
                        .queryParam("COORD_TYPE", "GEODETIC")
                        .queryParam("SITE_COORD", sitioHorizons)
                        .queryParam("START_TIME", "'" + FECHA.format(inicio) + "'")
                        .queryParam("STOP_TIME", "'" + FECHA.format(fin) + "'")
                        .queryParam("STEP_SIZE", "'" + pasoMinutos + "m'")
                        .queryParam("QUANTITIES", "'4,10'")
                        .queryParam("CSV_FORMAT", "YES")
                        .queryParam("TIME_DIGITS", "MINUTES")
                        .build())
                .retrieve()
                .body(String.class);
    }
}

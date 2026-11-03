package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;

/** Consulta y conserva una hora el pronóstico de 16 días por coordenadas del sitio (plan C.6). */
@Service
@Profile("!fake")
public class OpenMeteoClient {
    private final OpenMeteoHttp http;
    private final OpenMeteoParser parser;

    public OpenMeteoClient(OpenMeteoHttp http, OpenMeteoParser parser) {
        this.http = http;
        this.parser = parser;
    }

    @Cacheable(cacheNames = "pronostico", key = "#p0.latitud() + ':' + #p0.longitud()")
    public List<MuestraClima> pronostico(CoordenadasSitio sitio) {
        if (sitio == null) {
            throw new IllegalArgumentException("El sitio del pronóstico es obligatorio");
        }
        return parser.leer(http.consultar(sitio));
    }
}
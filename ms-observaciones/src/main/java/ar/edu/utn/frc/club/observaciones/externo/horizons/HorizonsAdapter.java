package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Instant;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/** Aísla el dominio del formato de respuesta de Horizons. */
@Service
@Profile("!fake")
public class HorizonsAdapter implements ProveedorEfemerides {
    private final HorizonsHttp http;
    private final HorizonsParser parser;

    public HorizonsAdapter(HorizonsHttp http, ObjectMapper json) {
        this.http = http;
        this.parser = new HorizonsParser(json);
    }

    /** La clave automática contiene exactamente comando, sitio, inicio, fin y paso (plan C.6). */
    @Override
    @Cacheable("efemerides")
    public List<Posicion> posiciones(String comando, CoordenadasSitio sitio,
                                    Instant inicio, Instant fin, int pasoMinutos) {
        if (comando == null || comando.isBlank() || sitio == null || inicio == null || fin == null
                || !inicio.isBefore(fin) || pasoMinutos <= 0) {
            throw new IllegalArgumentException("Pedido de efemérides inválido");
        }
        if (inicio.getEpochSecond() % 60 != 0 || fin.getEpochSecond() % 60 != 0
                || inicio.getNano() != 0 || fin.getNano() != 0) {
            throw new IllegalArgumentException("Horizons requiere instantes con precisión de minutos");
        }
        List<Posicion> posiciones = parser.leer(http.consultar(comando, sitio, inicio, fin, pasoMinutos));
        List<Instant> esperados = new FranjaHoraria(inicio, fin).muestras(Duration.ofMinutes(pasoMinutos));
        Set<Instant> recibidos = new HashSet<>(posiciones.stream().map(Posicion::instante).toList());
        if (!recibidos.containsAll(esperados)) {
            throw new ErrorRespuestaExterna("Horizons omitió una muestra del turno");
        }
        return posiciones;
    }
}

package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/** Convierte las series paralelas del JSON de Open-Meteo a muestras horarias del dominio. */
@Component
public class OpenMeteoParser {
    private final ObjectMapper json;

    public OpenMeteoParser(ObjectMapper json) {
        this.json = json;
    }

    public List<MuestraClima> leer(String cuerpo) {
        try {
            Respuesta respuesta = json.readValue(cuerpo, Respuesta.class);
            Horario horario = respuesta == null ? null : respuesta.horario();
            if (horario == null || horario.tiempos() == null || horario.tiempos().isEmpty()
                    || horario.nubosidad() == null || horario.viento() == null || horario.humedad() == null
                    || horario.tiempos().size() != horario.nubosidad().size()
                    || horario.tiempos().size() != horario.viento().size()
                    || horario.tiempos().size() != horario.humedad().size()) {
                throw new ErrorPronosticoExterno("Open-Meteo devolvió series horarias incompletas");
            }
            List<MuestraClima> muestras = new ArrayList<>(horario.tiempos().size());
            for (int i = 0; i < horario.tiempos().size(); i++) {
                Double nubosidad = horario.nubosidad().get(i);
                Double viento = horario.viento().get(i);
                Double humedad = horario.humedad().get(i);
                if (nubosidad == null || viento == null || humedad == null) {
                    throw new ErrorPronosticoExterno("Open-Meteo omitió un valor horario requerido");
                }
                String tiempo = horario.tiempos().get(i);
                if (tiempo == null || tiempo.isBlank()) {
                    throw new ErrorPronosticoExterno("Open-Meteo omitió el instante de una muestra");
                }
                muestras.add(new MuestraClima(instante(tiempo), nubosidad, viento, humedad));
            }
            return List.copyOf(muestras);
        } catch (JsonProcessingException | DateTimeParseException | IllegalArgumentException error) {
            if (error instanceof ErrorPronosticoExterno externo) {
                throw externo;
            }
            throw new ErrorPronosticoExterno("No se pudo interpretar el pronóstico de Open-Meteo", error);
        }
    }

    private static Instant instante(String valor) {
        try {
            return OffsetDateTime.parse(valor).toInstant();
        } catch (DateTimeParseException sinOffset) {
            return LocalDateTime.parse(valor).toInstant(ZoneOffset.UTC);
        }
    }

    private record Respuesta(@JsonProperty("hourly") Horario horario) { }
    private record Horario(@JsonProperty("time") List<String> tiempos,
                           @JsonProperty("cloud_cover") List<Double> nubosidad,
                           @JsonProperty("wind_speed_10m") List<Double> viento,
                           @JsonProperty("relative_humidity_2m") List<Double> humedad) { }
}
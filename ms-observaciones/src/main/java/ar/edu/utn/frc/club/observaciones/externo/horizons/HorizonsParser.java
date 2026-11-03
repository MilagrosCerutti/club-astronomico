package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Traduce el JSON de Horizons y su tabla CSV al tipo Posicion del dominio. */
final class HorizonsParser {
    private static final String INICIO = "$$SOE";
    private static final String FIN = "$$EOE";
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("uuuu-MMM-dd HH:mm", Locale.ENGLISH);

    private final ObjectMapper json;

    HorizonsParser(ObjectMapper json) {
        this.json = json;
    }

    List<Posicion> leer(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            throw new ErrorRespuestaExterna("Horizons devolvió un cuerpo vacío");
        }
        try {
            JsonNode raiz = json.readTree(cuerpo);
            if (raiz == null || !raiz.isObject()) {
                throw new ErrorRespuestaExterna("Horizons no devolvió un objeto JSON");
            }
            if (raiz.hasNonNull("error")) {
                throw new ErrorRespuestaExterna("Horizons informó un error: " + raiz.path("error").asText());
            }
            JsonNode resultado = raiz.path("result");
            if (!resultado.isTextual()) {
                throw new ErrorRespuestaExterna("Horizons no devolvió el campo result");
            }
            return leerTabla(resultado.asText());
        } catch (JsonProcessingException e) {
            throw new ErrorRespuestaExterna("Horizons devolvió JSON inválido", e);
        }
    }

    private static List<Posicion> leerTabla(String resultado) {
        int inicio = resultado.indexOf(INICIO);
        int fin = resultado.indexOf(FIN);
        if (inicio < 0 || fin <= inicio) {
            throw new ErrorRespuestaExterna("Horizons no devolvió la tabla entre $$SOE y $$EOE");
        }
        List<Posicion> posiciones = new ArrayList<>();
        for (String fila : resultado.substring(inicio + INICIO.length(), fin).split("\\R")) {
            if (!fila.isBlank()) {
                posiciones.add(leerFila(fila));
            }
        }
        if (posiciones.isEmpty()) {
            throw new ErrorRespuestaExterna("Horizons devolvió una tabla vacía");
        }
        return List.copyOf(posiciones);
    }

    private static Posicion leerFila(String fila) {
        String[] columnas = fila.split(",", -1);
        if (columnas.length < 6) {
            throw new ErrorRespuestaExterna("La fila de Horizons no tiene las seis columnas esperadas");
        }
        try {
            Instant instante = LocalDateTime.parse(columnas[0].strip(), FECHA).toInstant(ZoneOffset.UTC);
            double azimut = Double.parseDouble(columnas[3].strip());
            double elevacion = Double.parseDouble(columnas[4].strip());
            double iluminacion = Double.parseDouble(columnas[5].strip());
            return new Posicion(instante, elevacion, azimut, iluminacion);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new ErrorRespuestaExterna("La fila de Horizons tiene datos inválidos", e);
        }
    }
}

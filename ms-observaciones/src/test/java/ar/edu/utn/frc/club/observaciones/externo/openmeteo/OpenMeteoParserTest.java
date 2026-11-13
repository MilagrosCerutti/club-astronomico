package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class OpenMeteoParserTest {
    private final OpenMeteoParser parser = new OpenMeteoParser(new ObjectMapper());

    @Test
    void convierteSeriesParalelasAUtcYConservaLosValores() {
        String json = """
                {"hourly":{"time":["2026-10-20T01:00","2026-10-20T02:00+00:00"],
                "cloud_cover":[1,41],"wind_speed_10m":[9.9,12.0],"relative_humidity_2m":[87,85]}}
                """;

        List<MuestraClima> muestras = parser.leer(json);

        assertThat(muestras).containsExactly(
                new MuestraClima(Instant.parse("2026-10-20T01:00:00Z"), 1, 9.9, 87),
                new MuestraClima(Instant.parse("2026-10-20T02:00:00Z"), 41, 12, 85));
    }

    @Test
    void rechazaSeriesDeDistintaLongitud() {
        assertThatThrownBy(() -> parser.leer("""
                {"hourly":{"time":["2026-10-20T01:00"],"cloud_cover":[],
                "wind_speed_10m":[1],"relative_humidity_2m":[20]}}
                """))
                .isInstanceOf(ErrorPronosticoExterno.class);
    }

    @Test
    void rechazaRespuestaSinColumnasClimaticasRequeridas() {
        assertThatThrownBy(() -> parser.leer("""
                {"hourly":{"time":["2026-10-20T08:00"],"cloud_cover":[10]}}
                """))
                .isInstanceOf(ErrorPronosticoExterno.class);
    }

    @Test
    void rechazaValoresNulosYFueraDeRango() {
        assertThatThrownBy(() -> parser.leer("""
                {"hourly":{"time":["2026-10-20T01:00"],"cloud_cover":[null],
                "wind_speed_10m":[1],"relative_humidity_2m":[20]}}
                """))
                .isInstanceOf(ErrorPronosticoExterno.class);
        assertThatThrownBy(() -> new MuestraClima(Instant.EPOCH, 101, 1, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechazaJsonVacioOInvalido() {
        assertThatThrownBy(() -> parser.leer(" ")).isInstanceOf(ErrorPronosticoExterno.class);
        assertThatThrownBy(() -> parser.leer("{no-json" )).isInstanceOf(ErrorPronosticoExterno.class);
    }
    @Test
    void rechazaInstanteFaltante() {
        assertThatThrownBy(() -> parser.leer("""
                {"hourly":{"time":[null],"cloud_cover":[1],"wind_speed_10m":[1],"relative_humidity_2m":[20]}}
                """))
                .isInstanceOf(ErrorPronosticoExterno.class);
    }
}
package ar.edu.utn.frc.club.observaciones.externo.horizons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.ObjectMapper;

class HorizonsParserTest {
    private final HorizonsParser parser = new HorizonsParser(new ObjectMapper());

    @Test
    void interpretaLosValoresRealesDeMarteSolYLuna() throws IOException {
        Posicion marte = parser.leer(fixture("marte.json")).getFirst();
        assertThat(marte.instante()).isEqualTo(Instant.parse("2026-10-20T08:30:00Z"));
        assertThat(marte.elevacionGrados()).isEqualTo(26.177192);
        assertThat(marte.azimutGrados()).isEqualTo(40.060658);
        assertThat(marte.iluminacionPorcentaje()).isEqualTo(89.74740);

        Posicion sol = parser.leer(fixture("sol.json")).getFirst();
        assertThat(sol.elevacionGrados()).isEqualTo(-7.786685);
        assertThat(sol.azimutGrados()).isEqualTo(108.392133);
        assertThat(sol.iluminacionPorcentaje()).isEqualTo(100.0);

        Posicion luna = parser.leer(fixture("luna.json")).getFirst();
        assertThat(luna.elevacionGrados()).isEqualTo(-26.321296);
        assertThat(luna.azimutGrados()).isEqualTo(223.265633);
        assertThat(luna.iluminacionPorcentaje()).isEqualTo(65.79247);
    }

    @Test
    void conservaElPasoYElOrdenDeLasPosiciones() throws IOException {
        List<Posicion> posiciones = parser.leer(fixture("marte.json"));
        assertThat(posiciones).hasSize(2);
        assertThat(posiciones.get(1).instante()).isEqualTo(Instant.parse("2026-10-20T09:00:00Z"));
    }

    @Test
    void rechazaRespuestasSinTablaYErroresDeHorizons() throws IOException {
        assertThatThrownBy(() -> parser.leer(fixture("sin-marcas.json")))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("$$SOE");
        assertThatThrownBy(() -> parser.leer("{\"error\":\"comando inválido\"}"))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("comando inválido");
        assertThatThrownBy(() -> parser.leer("no es json"))
                .isInstanceOf(ErrorRespuestaExterna.class);
        assertThatThrownBy(() -> parser.leer(null))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("vacío");
    }

    @Test
    void rechazaFilasIncompletasYTablasVacias() {
        assertThatThrownBy(() -> parser.leer("{\"result\":\"$$SOE\\n2026-Oct-20 08:30,N,\\n$$EOE\"}"))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("seis columnas");
        assertThatThrownBy(() -> parser.leer("{\"result\":\"$$SOE\\n$$EOE\"}"))
                .isInstanceOf(ErrorRespuestaExterna.class)
                .hasMessageContaining("vacía");
    }

    private static String fixture(String archivo) throws IOException {
        try (var entrada = HorizonsParserTest.class.getResourceAsStream("/horizons/" + archivo)) {
            if (entrada == null) {
                throw new IOException("Fixture no encontrado: " + archivo);
            }
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

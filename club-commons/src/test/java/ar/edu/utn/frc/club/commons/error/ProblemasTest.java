package ar.edu.utn.frc.club.commons.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;

class ProblemasTest {

    // El mismo builder con el que Spring Boot arma el ObjectMapper de los servicios
    private final ObjectMapper mapper = Jackson2ObjectMapperBuilder.json().build();

    @Test
    void elJsonDelReglaNegocioEsElDelAnexoA4() throws Exception {
        ProblemDetail problema = Problemas.reglaNegocio("R8", "R8_ALTURA_MINIMA",
                "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC", "/api/reservas");

        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/regla-negocio",
                  "title": "Regla de negocio violada",
                  "status": 422,
                  "detail": "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC",
                  "instance": "/api/reservas",
                  "codigo": "R8_ALTURA_MINIMA",
                  "regla": "R8"
                }
                """, mapper.writeValueAsString(problema), true);
    }

    @Test
    void fueraDelReglaNegocioNoHayRegla() throws Exception {
        ProblemDetail problema = Problemas.crear(HttpStatus.NOT_FOUND, "EQUIPO_NO_ENCONTRADO",
                "No existe el equipo 99", "/api/equipos/99");

        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/no-encontrado",
                  "title": "Recurso no encontrado",
                  "status": 404,
                  "detail": "No existe el equipo 99",
                  "instance": "/api/equipos/99",
                  "codigo": "EQUIPO_NO_ENCONTRADO"
                }
                """, mapper.writeValueAsString(problema), true);
    }

    @Test
    void validacionOrdenaLosErroresPorCampo() throws Exception {
        ProblemDetail problema = Problemas.validacion("Hay datos inválidos", List.of(
                new ErrorCampo("inicio", "no debe ser nulo"),
                new ErrorCampo("equipoId", "no debe ser nulo"),
                new ErrorCampo("equipoId", "debe ser mayor que 0")), "/api/reservas");

        JSONAssert.assertEquals("""
                {
                  "type": "https://club-astronomico.local/errores/validacion",
                  "title": "Datos de entrada inválidos",
                  "status": 400,
                  "detail": "Hay datos inválidos",
                  "instance": "/api/reservas",
                  "codigo": "VALIDACION",
                  "errores": [
                    { "campo": "equipoId", "mensaje": "debe ser mayor que 0" },
                    { "campo": "equipoId", "mensaje": "no debe ser nulo" },
                    { "campo": "inicio", "mensaje": "no debe ser nulo" }
                  ]
                }
                """, mapper.writeValueAsString(problema), true);
    }

    @Test
    void sinInstanciaNoSeCompleta() {
        assertThat(Problemas.crear(HttpStatus.FORBIDDEN, CodigosError.PROHIBIDO, "x", null).getInstance()).isNull();
    }

    @Test
    void typeYTitlePorEstado() {
        assertTipo(HttpStatus.UNAUTHORIZED, "no-autenticado", "No autenticado");
        assertTipo(HttpStatus.FORBIDDEN, "prohibido", "Acceso prohibido");
        assertTipo(HttpStatus.METHOD_NOT_ALLOWED, "metodo-no-permitido", "Método no permitido");
        assertTipo(HttpStatus.CONFLICT, "conflicto", "Conflicto con el estado actual");
        assertTipo(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "tipo-no-soportado", "Tipo de contenido no soportado");
        assertTipo(HttpStatus.SERVICE_UNAVAILABLE, "servicio-no-disponible", "Servicio no disponible");
        assertTipo(HttpStatus.INTERNAL_SERVER_ERROR, "error-interno", "Error interno");
    }

    @Test
    void otro4xxEsSolicitudNoSoportadaYOtro5xxEsErrorInterno() {
        assertTipo(HttpStatus.NOT_ACCEPTABLE, "solicitud-no-soportada", "Solicitud no soportada");
        assertTipo(HttpStatus.PAYLOAD_TOO_LARGE, "solicitud-no-soportada", "Solicitud no soportada");
        assertTipo(HttpStatus.BAD_GATEWAY, "error-interno", "Error interno");
    }

    @Test
    void desdeUnaReglaNegocioLlevaLaRegla() {
        ProblemDetail problema = Problemas.desde(
                new ReglaNegocioException("R2", "R2_CUPO_AGOTADO", "Cupo semanal agotado"), "/api/reservas");

        assertThat(problema.getStatus()).isEqualTo(422);
        assertThat(problema.getDetail()).isEqualTo("Cupo semanal agotado");
        assertThat(problema.getProperties())
                .containsEntry("codigo", "R2_CUPO_AGOTADO")
                .containsEntry("regla", "R2");
    }

    @Test
    void desdeOtraExcepcionUsaSuEstadoYSuCodigo() {
        ProblemDetail problema = Problemas.desde(
                new ConflictoException("SOLAPAMIENTO", "El equipo ya está reservado"), "/api/reservas");

        assertThat(problema.getStatus()).isEqualTo(409);
        assertThat(problema.getProperties()).containsEntry("codigo", "SOLAPAMIENTO").doesNotContainKey("regla");
    }

    /**
     * Por qué seguridad/ tiene que usar el ObjectMapper de Spring: con uno sin configurar,
     * codigo y regla quedan anidados en "properties" y el JSON ya no es el del Anexo A.4.
     */
    @Test
    void conUnObjectMapperSinConfigurarLasPropiedadesQuedanAnidadas() throws Exception {
        ProblemDetail problema = Problemas.crear(HttpStatus.FORBIDDEN, CodigosError.PROHIBIDO, "x", null);

        String json = new ObjectMapper().writeValueAsString(problema);

        assertThat(mapper.readTree(json).has("codigo")).isFalse();
        assertThat(mapper.readTree(json).path("properties").path("codigo").asText()).isEqualTo("PROHIBIDO");
    }

    private static void assertTipo(HttpStatus estado, String tipo, String titulo) {
        ProblemDetail problema = Problemas.crear(estado, "CUALQUIERA", "x", null);
        assertThat(problema.getType()).isEqualTo(URI.create(Problemas.BASE_TIPO + tipo));
        assertThat(problema.getTitle()).isEqualTo(titulo);
    }
}

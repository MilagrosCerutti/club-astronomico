package ar.edu.utn.frc.club.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Etapa 11 de 8.2: Swagger muestra todos los endpoints y ninguno que no exista. Lee el /v3/api-docs real,
 * del que se arma la interfaz de /swagger-ui.html, y lo compara contra los Anexos A.5 y A.3.
 * Misma configuración que ArranqueTest: comparten el contexto y el contenedor de PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class SwaggerDocumentacionTest {

    private static final String SOCIO_INSTRUCTOR_COMISION = "Roles: SOCIO, INSTRUCTOR, COMISION";
    private static final String INSTRUCTOR = "Roles: INSTRUCTOR";
    private static final String AUTENTICADO = "Cualquier usuario autenticado";

    /** Cada operación de A.5 y A.3 con el permiso que le corresponde (dominio, sección 9). */
    private static final Map<String, String> ESPERADAS = Map.ofEntries(
            Map.entry("GET /api/equipos", SOCIO_INSTRUCTOR_COMISION),
            Map.entry("GET /api/equipos/{id}", SOCIO_INSTRUCTOR_COMISION),
            Map.entry("POST /api/equipos", INSTRUCTOR),
            Map.entry("PUT /api/equipos/{id}", INSTRUCTOR),
            Map.entry("POST /api/equipos/{id}/mantenimiento/inicio", INSTRUCTOR),
            Map.entry("POST /api/equipos/{id}/mantenimiento/fin", INSTRUCTOR),
            Map.entry("POST /api/equipos/{id}/reparacion", INSTRUCTOR),
            Map.entry("POST /api/equipos/{id}/danios", INSTRUCTOR),
            Map.entry("GET /api/equipos/{id}/danios", "Roles: INSTRUCTOR, COMISION"),
            Map.entry("GET /api/equipos/ping", AUTENTICADO),
            Map.entry("GET /internal/equipos/{id}", AUTENTICADO),
            Map.entry("GET /internal/equipos", AUTENTICADO),
            Map.entry("POST /internal/equipos/{id}/horas", "Roles: SERVICIO"),
            Map.entry("POST /internal/equipos/{id}/danios", "Roles: SERVICIO"));

    /**
     * Los códigos que cada operación de verdad devuelve: el de éxito, 401 siempre, 403 si pide un rol, y los propios
     * de cada endpoint (documento 14, sección 4.3). Uno de más o de menos es una documentación que no dice la verdad.
     */
    private static final Map<String, Set<String>> CODIGOS = Map.ofEntries(
            Map.entry("GET /api/equipos", Set.of("200", "401", "403")),
            Map.entry("GET /api/equipos/{id}", Set.of("200", "400", "401", "403", "404")),
            Map.entry("POST /api/equipos", Set.of("201", "400", "401", "403")),
            Map.entry("PUT /api/equipos/{id}", Set.of("200", "400", "401", "403", "404", "409")),
            Map.entry("POST /api/equipos/{id}/mantenimiento/inicio", Set.of("200", "400", "401", "403", "404", "409")),
            Map.entry("POST /api/equipos/{id}/mantenimiento/fin", Set.of("200", "400", "401", "403", "404", "409")),
            Map.entry("POST /api/equipos/{id}/reparacion", Set.of("200", "400", "401", "403", "404", "409")),
            Map.entry("POST /api/equipos/{id}/danios", Set.of("201", "400", "401", "403", "404", "409")),
            Map.entry("GET /api/equipos/{id}/danios", Set.of("200", "400", "401", "403", "404")),
            Map.entry("GET /api/equipos/ping", Set.of("200", "401")),
            Map.entry("GET /internal/equipos/{id}", Set.of("200", "400", "401", "404")),
            Map.entry("GET /internal/equipos", Set.of("200", "400", "401")),
            Map.entry("POST /internal/equipos/{id}/horas", Set.of("200", "400", "401", "403", "404", "409")),
            Map.entry("POST /internal/equipos/{id}/danios", Set.of("201", "200", "400", "401", "403", "404", "409")));

    @Autowired
    private MockMvc mvc;

    private JsonNode documentacion;

    @BeforeEach
    void leerApiDocs() throws Exception {
        String json = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        documentacion = new ObjectMapper().readTree(json);
    }

    /** "METODO /ruta" → el nodo de la operación, para cada operación documentada. */
    private Map<String, JsonNode> nodos() {
        Map<String, JsonNode> operaciones = new HashMap<>();
        Iterator<Map.Entry<String, JsonNode>> rutas = documentacion.path("paths").fields();
        while (rutas.hasNext()) {
            Map.Entry<String, JsonNode> ruta = rutas.next();
            ruta.getValue().fields().forEachRemaining(metodo -> operaciones.put(
                    metodo.getKey().toUpperCase() + " " + ruta.getKey(), metodo.getValue()));
        }
        return operaciones;
    }

    /** "METODO /ruta" → descripción. */
    private Map<String, String> operaciones() {
        Map<String, String> operaciones = new HashMap<>();
        nodos().forEach((operacion, nodo) -> operaciones.put(operacion, nodo.path("description").asText()));
        return operaciones;
    }

    @Test
    void estanLasCatorceOperacionesYNingunaQueNoExista() {
        assertThat(operaciones().keySet()).containsExactlyInAnyOrderElementsOf(ESPERADAS.keySet());
    }

    /** Los roles van al final: antes puede estar la descripción del @Operation. */
    @Test
    void cadaOperacionMuestraSusRoles() {
        operaciones().forEach((operacion, descripcion) ->
                assertThat(descripcion).as(operacion).endsWith(ESPERADAS.get(operacion)));
    }

    @Test
    void cadaOperacionTieneSuResumen() {
        nodos().forEach((operacion, nodo) -> assertThat(nodo.path("summary").asText()).as(operacion).isNotBlank());
    }

    @Test
    void cadaOperacionDocumentaExactamenteLosCodigosQueDevuelve() {
        assertThat(nodos().keySet()).containsExactlyInAnyOrderElementsOf(CODIGOS.keySet());
        nodos().forEach((operacion, nodo) -> {
            Set<String> codigos = new TreeSet<>();
            nodo.path("responses").fieldNames().forEachRemaining(codigos::add);
            assertThat(codigos).as(operacion).containsExactlyInAnyOrderElementsOf(CODIGOS.get(operacion));
        });
    }

    /** Todo error es un ProblemDetail de commons: application/problem+json, con codigo y errores. */
    @Test
    void cadaErrorDocumentaElProblemDetail() {
        nodos().forEach((operacion, nodo) -> nodo.path("responses").fields().forEachRemaining(respuesta -> {
            if (Integer.parseInt(respuesta.getKey()) >= 400) {
                assertThat(respuesta.getValue().at("/content/application~1problem+json/schema/$ref").asText())
                        .as(operacion + " " + respuesta.getKey())
                        .isEqualTo("#/components/schemas/ProblemDetail");
            }
        }));
        JsonNode problema = documentacion.at("/components/schemas/ProblemDetail/properties");
        assertThat(List.of("type", "title", "status", "detail", "instance", "codigo", "regla", "errores"))
                .allSatisfy(campo -> assertThat(problema.has(campo)).as(campo).isTrue());
    }

    /** El 403 sale solo donde hay un rol que no se puede tener: con isAuthenticated() alcanza con el token. */
    @Test
    void elDe403SaleSoloDondeSePideUnRol() {
        assertThat(documentacion.at("/paths/~1internal~1equipos~1{id}/get/responses").has("403")).isFalse();
        assertThat(documentacion.at("/paths/~1internal~1equipos~1{id}~1horas/post/responses").has("403")).isTrue();
    }

    @Test
    void elTokenJwtEstaDeclaradoYSeAplicaATodo() {
        JsonNode esquema = documentacion.path("components").path("securitySchemes").path("bearer-jwt");
        assertThat(esquema.path("type").asText()).isEqualTo("http");
        assertThat(esquema.path("scheme").asText()).isEqualTo("bearer");
        assertThat(esquema.path("bearerFormat").asText()).isEqualTo("JWT");
        assertThat(documentacion.path("security").get(0).has("bearer-jwt")).isTrue();
    }

    @Test
    void elAltaDeEquipoDocumentaElCodigo201() {
        JsonNode respuestas = documentacion.at("/paths/~1api~1equipos/post/responses");
        assertThat(respuestas.has("201")).isTrue();
        assertThat(respuestas.has("200")).isFalse();
    }

    @Test
    void elDanioInternoDocumenta201Y200PorLaIdempotencia() {
        JsonNode respuestas = documentacion.at("/paths/~1internal~1equipos~1{id}~1danios/post/responses");
        assertThat(respuestas.has("201")).isTrue();
        assertThat(respuestas.has("200")).isTrue();
    }

    @Test
    void tieneTituloYSeccionesLegibles() {
        assertThat(documentacion.path("info").path("title").asText()).isEqualTo("ms-equipamiento");
        assertThat(documentacion.findValuesAsText("name"))
                .contains("Equipos", "Daños", "Internos: equipos", "Internos: daños", "Ping");
    }
}

package ar.edu.utn.frc.club.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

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

    @Autowired
    private MockMvc mvc;

    private JsonNode documentacion;

    @BeforeEach
    void leerApiDocs() throws Exception {
        String json = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        documentacion = new ObjectMapper().readTree(json);
    }

    /** "METODO /ruta" → descripción, para cada operación documentada. */
    private Map<String, String> operaciones() {
        Map<String, String> operaciones = new HashMap<>();
        Iterator<Map.Entry<String, JsonNode>> rutas = documentacion.path("paths").fields();
        while (rutas.hasNext()) {
            Map.Entry<String, JsonNode> ruta = rutas.next();
            ruta.getValue().fields().forEachRemaining(metodo -> operaciones.put(
                    metodo.getKey().toUpperCase() + " " + ruta.getKey(),
                    metodo.getValue().path("description").asText()));
        }
        return operaciones;
    }

    @Test
    void estanLasCatorceOperacionesYNingunaQueNoExista() {
        assertThat(operaciones().keySet()).containsExactlyInAnyOrderElementsOf(ESPERADAS.keySet());
    }

    @Test
    void cadaOperacionMuestraSusRoles() {
        assertThat(operaciones()).containsExactlyInAnyOrderEntriesOf(ESPERADAS);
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

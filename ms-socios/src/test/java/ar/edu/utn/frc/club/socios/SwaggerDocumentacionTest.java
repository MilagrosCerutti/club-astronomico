package ar.edu.utn.frc.club.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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

import ar.edu.utn.frc.club.socios.socio.IdSocio;

/**
 * Etapa 11 de 8.2: Swagger muestra todos los endpoints y ninguno que no exista. Lee el /v3/api-docs real, del que se
 * arma la interfaz de /swagger-ui.html, y lo compara contra los Anexos A.5 y A.3 (con la decisión 0023), como el
 * SwaggerDocumentacionTest de ms-equipamiento. Misma configuración que ArranqueTest: comparten el contexto y el
 * contenedor de PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class SwaggerDocumentacionTest {

    private static final String COMISION = "Roles: COMISION";
    private static final String COMISION_INSTRUCTOR = "Roles: COMISION, INSTRUCTOR";
    private static final String AUTENTICADO = "Cualquier usuario autenticado";
    /** Decisión 0023, punto 1, y A.5 para las habilitaciones: INSTRUCTOR, COMISION, o SOCIO si es él. */
    private static final String SUBRECURSO_PROPIO =
            "Permiso: hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)";

    /** Cada operación de A.5 y A.3 con el permiso que le corresponde (dominio, sección 9; decisión 0023). */
    private static final Map<String, String> ESPERADAS = Map.ofEntries(
            Map.entry("GET /api/socios/ping", AUTENTICADO),
            Map.entry("GET /api/socios", COMISION_INSTRUCTOR),
            Map.entry("GET /api/socios/{id}", COMISION_INSTRUCTOR),
            Map.entry("GET /api/socios/yo", "Roles: SOCIO"),
            Map.entry("POST /api/socios", COMISION),
            Map.entry("PUT /api/socios/{id}", COMISION),
            Map.entry("PATCH /api/socios/{id}/cuota", COMISION),
            Map.entry("PATCH /api/socios/{id}/categoria", COMISION),
            Map.entry("GET /api/socios/{id}/inasistencias", SUBRECURSO_PROPIO),
            Map.entry("GET /api/socios/{id}/suspensiones", SUBRECURSO_PROPIO),
            Map.entry("POST /api/socios/{id}/suspensiones", COMISION),
            Map.entry("DELETE /api/socios/{id}/suspensiones/{sid}", COMISION),
            Map.entry("GET /api/socios/{id}/habilitaciones", SUBRECURSO_PROPIO),
            Map.entry("POST /api/habilitaciones", "Roles: INSTRUCTOR"),
            Map.entry("GET /internal/socios/{sub}/elegibilidad", "Permiso: hasAnyRole('SERVICIO', 'INSTRUCTOR', "
                    + "'COMISION') or (hasRole('SOCIO') and #sub == authentication.name)"),
            Map.entry("POST /internal/socios/{sub}/inasistencias", "Roles: SERVICIO"));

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

    /** Las claves de un objeto JSON, en orden. */
    private static List<String> claves(JsonNode nodo) {
        List<String> claves = new ArrayList<>();
        nodo.fieldNames().forEachRemaining(claves::add);
        return claves;
    }

    /** Puntero JSON a las respuestas de una operación ("/" de la ruta se escribe "~1"). */
    private JsonNode respuestas(String ruta, String metodo) {
        return documentacion.at("/paths/" + ruta.replace("/", "~1") + "/" + metodo + "/responses");
    }

    @Test
    void estanLasDieciseisOperacionesYNingunaQueNoExista() {
        assertThat(operaciones().keySet()).containsExactlyInAnyOrderElementsOf(ESPERADAS.keySet());
    }

    /**
     * Termina con sus roles: el personalizador los agrega después del texto del @Operation, si hay uno (en
     * ms-equipamiento se compara la descripción entera porque sus operaciones no tienen texto propio).
     */
    @Test
    void cadaOperacionMuestraSusRolesAlFinalDeLaDescripcion() {
        Map<String, String> operaciones = operaciones();
        ESPERADAS.forEach((operacion, roles) ->
                assertThat(operaciones.get(operacion)).as(operacion).endsWith(roles));
    }

    /** Cada operación tiene título (summary): sin @Operation, Swagger UI muestra solo la ruta. */
    @Test
    void cadaOperacionTieneTitulo() {
        documentacion.path("paths").fields().forEachRemaining(ruta -> ruta.getValue().fields().forEachRemaining(
                metodo -> assertThat(metodo.getValue().path("summary").asText())
                        .as(metodo.getKey().toUpperCase() + " " + ruta.getKey())
                        .isNotBlank()));
    }

    @Test
    void elTokenJwtEstaDeclaradoYSeAplicaATodo() {
        JsonNode esquema = documentacion.path("components").path("securitySchemes").path("bearer-jwt");
        assertThat(esquema.path("type").asText()).isEqualTo("http");
        assertThat(esquema.path("scheme").asText()).isEqualTo("bearer");
        assertThat(esquema.path("bearerFormat").asText()).isEqualTo("JWT");
        assertThat(documentacion.path("security").get(0).has("bearer-jwt")).isTrue();
    }

    // Códigos de éxito (decisión 0023, puntos 4, 6 y 7; A.3)

    @Test
    void elAltaDeSocioDocumentaSolo201() {
        assertThat(claves(respuestas("/api/socios", "post"))).containsExactly("201");
    }

    @Test
    void laSuspensionDocumenta201YElLevantamiento204() {
        assertThat(claves(respuestas("/api/socios/{id}/suspensiones", "post"))).containsExactly("201");
        assertThat(claves(respuestas("/api/socios/{id}/suspensiones/{sid}", "delete"))).containsExactly("204");
    }

    @Test
    void otorgarUnaHabilitacionDocumenta201Y200() {
        assertThat(claves(respuestas("/api/habilitaciones", "post"))).containsExactlyInAnyOrder("201", "200");
    }

    /** A.3: 201 si es nueva, 200 si esa reservaId ya estaba registrada. */
    @Test
    void laInasistenciaInternaDocumenta201Y200PorLaIdempotencia() {
        assertThat(claves(respuestas("/internal/socios/{sub}/inasistencias", "post")))
                .containsExactlyInAnyOrder("201", "200");
    }

    // Esquemas y parámetros

    /** SuspensionPedido.isDesdeAnteriorAHasta tiene @JsonIgnore: no aparece como un campo del cuerpo. */
    @Test
    void elCuerpoDeLaSuspensionTieneSoloDesdeYHasta() {
        assertThat(claves(documentacion.at("/components/schemas/SuspensionPedido/properties")))
                .containsExactlyInAnyOrder("desde", "hasta");
    }

    /** El pedido de A: aclarar que es el número guardado, no un conteo de ahora. */
    @Test
    void inasistenciasEnVentanaExplicaQueEsElNumeroGuardado() {
        assertThat(documentacion.at("/components/schemas/InasistenciaDTO/properties/inasistenciasEnVentana/description")
                .asText()).contains("al registrar esta inasistencia");
    }

    /** El sub sale del token (@AuthenticationPrincipal Jwt): no es un parámetro del pedido. */
    @Test
    void elSocioPropioNoPideParametros() {
        assertThat(documentacion.at("/paths/~1api~1socios~1yo/get/parameters").isMissingNode()).isTrue();
    }

    /** El {id} es un String con el patrón de @IdSocio (decisión 0023, punto 2). */
    @Test
    void elIdDeLaRutaMuestraElPatronDeIdSocio() {
        JsonNode id = documentacion.at("/paths/~1api~1socios~1{id}/get/parameters/0");
        assertThat(id.path("name").asText()).isEqualTo("id");
        assertThat(id.path("schema").path("type").asText()).isEqualTo("string");
        assertThat(id.path("schema").path("pattern").asText()).isEqualTo(IdSocio.PATRON);
    }

    /** En los cuerpos, el patrón lo pone el @Schema: swagger-core no ve el @Pattern que está dentro de @IdSocio. */
    @Test
    void elIdDelAltaYElSocioIdDeLaHabilitacionMuestranElPatronDeIdSocio() {
        assertThat(documentacion.at("/components/schemas/SocioAltaPedido/properties/id/pattern").asText())
                .isEqualTo(IdSocio.PATRON);
        assertThat(documentacion.at("/components/schemas/HabilitacionPedido/properties/socioId/pattern").asText())
                .isEqualTo(IdSocio.PATRON);
    }

    @Test
    void tieneTituloYSeccionesLegibles() {
        assertThat(documentacion.path("info").path("title").asText()).isEqualTo("ms-socios");
        assertThat(documentacion.findValuesAsText("name")).contains("Socios", "Inasistencias", "Suspensiones",
                "Habilitaciones", "Internos: socios", "Ping");
    }
}

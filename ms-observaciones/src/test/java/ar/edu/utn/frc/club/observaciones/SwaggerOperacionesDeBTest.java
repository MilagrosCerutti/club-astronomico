package ar.edu.utn.frc.club.observaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.HashMap;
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
 * Etapa 11 de 8.2, la parte de B (documento 14 de B): las operaciones de B en el /v3/api-docs real. Solo las de B: el
 * cierre y todo /internal/**, que en ms-observaciones es solo el evento. Una lista de todo el servicio le fallaría a
 * cualquiera que agregue un endpoint. Misma configuración que ArranqueTest: comparten el contexto y el PostgreSQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class SwaggerOperacionesDeBTest {

    private static final String CIERRE = "POST /api/reservas/{id}/cierre";
    private static final String EVENTO = "POST /internal/eventos/equipos-no-operativos";

    /** Cada operación de B con sus roles y los códigos que de verdad devuelve (documento 14, sección 4.3). */
    private static final Map<String, String> ROLES = Map.of(CIERRE, "Roles: SOCIO, INSTRUCTOR", EVENTO, "Roles: SERVICIO");
    private static final Map<String, Set<String>> CODIGOS = Map.of(
            CIERRE, Set.of("200", "400", "401", "403", "404", "409", "422", "503"),
            EVENTO, Set.of("202", "400", "401", "403", "404", "500", "503"));

    @Autowired
    private MockMvc mvc;

    private JsonNode documentacion;

    @BeforeEach
    void leerApiDocs() throws Exception {
        String json = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        documentacion = new ObjectMapper().readTree(json);
    }

    /** "METODO /ruta" → nodo, para las rutas de B: la del cierre y las de /internal/**. */
    private Map<String, JsonNode> operacionesDeB() {
        Map<String, JsonNode> operaciones = new HashMap<>();
        documentacion.path("paths").fields().forEachRemaining(ruta -> {
            if (ruta.getKey().equals("/api/reservas/{id}/cierre") || ruta.getKey().startsWith("/internal/")) {
                ruta.getValue().fields().forEachRemaining(metodo ->
                        operaciones.put(metodo.getKey().toUpperCase() + " " + ruta.getKey(), metodo.getValue()));
            }
        });
        return operaciones;
    }

    @Test
    void estanLasDosOperacionesDeBYNingunaQueNoExista() {
        assertThat(operacionesDeB().keySet()).containsExactlyInAnyOrder(CIERRE, EVENTO);
    }

    @Test
    void cadaUnaTieneResumenYTerminaConSusRoles() {
        operacionesDeB().forEach((operacion, nodo) -> {
            assertThat(nodo.path("summary").asText()).as(operacion).isNotBlank();
            assertThat(nodo.path("description").asText()).as(operacion).endsWith(ROLES.get(operacion));
        });
    }

    @Test
    void cadaUnaDocumentaExactamenteLosCodigosQueDevuelve() {
        operacionesDeB().forEach((operacion, nodo) -> {
            Set<String> codigos = new TreeSet<>();
            nodo.path("responses").fieldNames().forEachRemaining(codigos::add);
            assertThat(codigos).as(operacion).containsExactlyInAnyOrderElementsOf(CODIGOS.get(operacion));
        });
    }

    /** Todo error es el ProblemDetail de commons, con codigo y errores (ProblemaDocumentado). */
    @Test
    void cadaErrorDocumentaElProblemDetail() {
        operacionesDeB().forEach((operacion, nodo) -> nodo.path("responses").fields().forEachRemaining(respuesta -> {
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
}

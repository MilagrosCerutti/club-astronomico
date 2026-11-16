package ar.edu.utn.frc.club.observaciones;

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

/**
 * Etapa 11 de 8.2, en los endpoints de reservas de D: Swagger los muestra a los seis, el POST declara 201 y cada uno
 * termina su descripción con los roles de A.5 (documento 17 de D). Lee el /v3/api-docs real, como el
 * SwaggerDocumentacionTest de ms-socios. Misma configuración que ArranqueTest: comparten el contexto y el contenedor de
 * PostgreSQL. No mira las operaciones de las otras dueñas ni /internal/**, que queda visible como en los otros dos
 * servicios (documento 17, sección 4).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class SwaggerReservasTest {

    /** Cada operación de D en A.5, con la línea de roles escrita a mano al final de su descripción. */
    private static final Map<String, String> ESPERADAS = Map.of(
            "GET /api/reservas/ping", "Roles: cualquier rol autenticado",
            "POST /api/reservas", "Roles: SOCIO",
            "GET /api/reservas", "Roles: SOCIO (solo las propias), INSTRUCTOR y COMISION (todas)",
            "GET /api/reservas/{id}", "Roles: SOCIO (solo la propia: si es ajena, 403), INSTRUCTOR y COMISION (cualquiera)",
            "PUT /api/reservas/{id}", "Roles: SOCIO dueño",
            "POST /api/reservas/{id}/cancelacion", "Roles: SOCIO dueño");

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

    /** Contiene, y no exactamente: el servicio también documenta el catálogo, el cierre, las noches y lo interno. */
    @Test
    void estanLasSeisOperacionesDeReservas() {
        assertThat(operaciones()).containsKeys(ESPERADAS.keySet().toArray(String[]::new));
    }

    /** A.5 y ReservaController.crear: responde 201 con Location, nunca 200. */
    @Test
    void crearDeclara201YNo200() {
        assertThat(claves(respuestas("/api/reservas", "post"))).contains("201").doesNotContain("200");
    }

    /** Escritos a mano (documento 17, sección 4): si cambia un @PreAuthorize, este test recuerda cambiar el texto. */
    @Test
    void cadaOperacionTerminaConSusRoles() {
        Map<String, String> operaciones = operaciones();
        ESPERADAS.forEach((operacion, roles) ->
                assertThat(operaciones.get(operacion)).as(operacion).endsWith(roles));
    }

    /** Sin content explícito, springdoc declara el tipo comodín (asterisco barra asterisco) en vez de application/json. */
    @Test
    void losExitosSonApplicationJsonConSuEsquema() {
        ESPERADAS.keySet().forEach(operacion -> {
            String[] partes = operacion.split(" ");
            JsonNode respuestas = respuestas(partes[1], partes[0].toLowerCase());
            String exito = partes[0].equals("POST") && partes[1].equals("/api/reservas") ? "201" : "200";
            JsonNode contenido = respuestas.path(exito).path("content");
            assertThat(claves(contenido)).as(operacion + " " + exito).containsExactly("application/json");
            assertThat(contenido.path("application/json").has("schema")).as(operacion + " " + exito).isTrue();
        });
        assertThat(respuestas("/api/reservas", "get").at("/200/content/application~1json/schema/type").asText())
                .isEqualTo("array");
    }

    /** El ejemplo del cuerpo es el pedido de A.5: con inicio y fin iguales o con segundos, "Try it out" daría 400. */
    @Test
    void elEjemploDelPedidoEsElDeA5() {
        JsonNode campos = documentacion.at("/components/schemas/ReservaPedido/properties");
        assertThat(campos.at("/equipoId/example").asLong()).isEqualTo(3);
        assertThat(campos.at("/objetoId/example").asLong()).isEqualTo(6);
        assertThat(campos.at("/sitioId/example").asLong()).isEqualTo(1);
        assertThat(campos.at("/inicio/example").asText()).isEqualTo("2026-11-15T02:00:00Z");
        assertThat(campos.at("/fin/example").asText()).isEqualTo("2026-11-15T04:00:00Z");
    }

    /**
     * Sin content explícito, springdoc les pone a los errores el esquema del éxito (un 404 diría que devuelve una
     * ReservaDTO). Cada error de D declara solo el tipo application/problem+json, sin esquema (documento 17, sección 4).
     */
    @Test
    void losErroresSonProblemJsonSinElEsquemaDelExito() {
        ESPERADAS.keySet().forEach(operacion -> {
            String[] partes = operacion.split(" ");
            JsonNode respuestas = respuestas(partes[1], partes[0].toLowerCase());
            // Todas tienen al menos el 401: así el test no pasa sin revisar nada si cambia la ruta
            assertThat(claves(respuestas)).as(operacion).contains("401");
            respuestas.fields().forEachRemaining(respuesta -> {
                if (respuesta.getKey().startsWith("2")) {
                    return;
                }
                JsonNode contenido = respuesta.getValue().path("content");
                assertThat(claves(contenido)).as(operacion + " " + respuesta.getKey())
                        .containsExactly("application/problem+json");
                assertThat(contenido.path("application/problem+json").has("schema"))
                        .as(operacion + " " + respuesta.getKey()).isFalse();
            });
        });
    }
}

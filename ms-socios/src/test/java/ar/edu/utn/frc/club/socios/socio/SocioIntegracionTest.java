package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;
import ar.edu.utn.frc.club.socios.Tokens;

/**
 * Alta y cambios de socios de punta a punta dentro del servicio, contra PostgreSQL (decisión 0022, puntos 4 y 5):
 * seguridad, validación, servicio, transacciones y base reales. Misma configuración que ArranqueTest, así comparten
 * el contexto y el contenedor; por eso el @AfterEach borra solo los socios que crea este test, por id: ArranqueTest
 * espera la tabla socio vacía, y otras filas podrían tener habilitaciones, suspensiones o inasistencias que apuntan
 * a ellas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class SocioIntegracionTest {

    private static final String NUEVO = "12345678-90ab-cdef-1234-567890abcdef";
    private static final String OTRO = "abcdef12-3456-7890-abcd-ef1234567890";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void borrarLosSociosDeEsteTest() {
        jdbc.update("DELETE FROM socio WHERE id IN (?, ?)", NUEVO, OTRO);
    }

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(Tokens.comision());
    }

    private ResultActions alta(String id, String nombre, String categoria, boolean cuotaAlDia) throws Exception {
        return mvc.perform(conCuerpo(post("/api/socios"), """
                { "id": "%s", "nombre": "%s", "categoria": "%s", "cuotaAlDia": %s }"""
                .formatted(id, nombre, categoria, cuotaAlDia)));
    }

    private Map<String, Object> fila(String id) {
        return jdbc.queryForMap("SELECT nombre, categoria, estado, cuota_al_dia FROM socio WHERE id = ?", id);
    }

    @Test
    void elAltaGuardaElSocioActivoYRespondeConLocationRelativo() throws Exception {
        alta(NUEVO, "Socio Nuevo", "INICIAL", false)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/socios/" + NUEVO))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));

        assertThat(fila(NUEVO)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "nombre", "Socio Nuevo", "categoria", "INICIAL", "estado", "ACTIVO", "cuota_al_dia", false));
    }

    /**
     * El test que demuestra Persistable (decisión 0022, punto 5): con save() haciendo merge, la segunda alta
     * respondería 201 y pisaría al socio. Con persist, la clave primaria la rechaza y la fila queda como estaba.
     */
    @Test
    void unAltaRepetidaResponde409YNoPisaAlSocioQueYaExiste() throws Exception {
        alta(NUEVO, "Nombre Original", "INICIAL", true).andExpect(status().isCreated());

        alta(NUEVO, "Otro Nombre", "INVESTIGADOR", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SOCIO_DUPLICADO"))
                .andExpect(jsonPath("$.instance").value("/api/socios"));

        assertThat(fila(NUEVO)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "nombre", "Nombre Original", "categoria", "INICIAL", "estado", "ACTIVO", "cuota_al_dia", true));
    }

    /** @PostPersist y @PostLoad: el que se acaba de guardar y el que se lee de la base ya no son nuevos. */
    @Test
    void unSocioGuardadoOLeidoDeLaBaseNoEsNuevo() {
        Socio guardado = socios.saveAndFlush(Socio.alta(NUEVO, "Socio Nuevo", CategoriaSocio.PLENO, true));

        assertThat(guardado.isNew()).isFalse();
        assertThat(socios.findById(NUEVO)).hasValueSatisfying(leido -> assertThat(leido.isNew()).isFalse());
    }

    /** Los tres cambios quedan guardados, y cada uno solo toca su campo. */
    @Test
    void laModificacionLaCuotaYLaCategoriaQuedanGuardadas() throws Exception {
        alta(OTRO, "Socio Otro", "INICIAL", true).andExpect(status().isCreated());

        mvc.perform(conCuerpo(put("/api/socios/{id}", OTRO), "{ \"nombre\": \"Socio Cambiado\", \"estado\": \"INACTIVO\" }"))
                .andExpect(status().isOk());
        assertThat(fila(OTRO)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "nombre", "Socio Cambiado", "categoria", "INICIAL", "estado", "INACTIVO", "cuota_al_dia", true));

        mvc.perform(conCuerpo(patch("/api/socios/{id}/cuota", OTRO), "{ \"cuotaAlDia\": false }"))
                .andExpect(status().isOk());
        assertThat(fila(OTRO)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "nombre", "Socio Cambiado", "categoria", "INICIAL", "estado", "INACTIVO", "cuota_al_dia", false));

        mvc.perform(conCuerpo(patch("/api/socios/{id}/categoria", OTRO), "{ \"categoria\": \"INVESTIGADOR\" }"))
                .andExpect(status().isOk());
        assertThat(fila(OTRO)).containsExactlyInAnyOrderEntriesOf(Map.of(
                "nombre", "Socio Cambiado", "categoria", "INVESTIGADOR", "estado", "INACTIVO", "cuota_al_dia", false));
    }

    /** La baja se ve en la elegibilidad que usa ms-observaciones (A.3): activo false, 200 y no 404. */
    @Test
    void unSocioDadoDeBajaApareceInactivoEnLaElegibilidad() throws Exception {
        alta(OTRO, "Socio Otro", "PLENO", true).andExpect(status().isCreated());
        mvc.perform(conCuerpo(put("/api/socios/{id}", OTRO), "{ \"nombre\": \"Socio Otro\", \"estado\": \"INACTIVO\" }"))
                .andExpect(status().isOk());

        mvc.perform(get("/internal/socios/{sub}/elegibilidad", OTRO).with(Tokens.servicio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.categoria").value("PLENO"));
    }

    @Test
    void cambiarUnSocioQueNoExisteResponde404() throws Exception {
        mvc.perform(conCuerpo(patch("/api/socios/{id}/cuota", NUEVO), "{ \"cuotaAlDia\": true }"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"));
    }
}

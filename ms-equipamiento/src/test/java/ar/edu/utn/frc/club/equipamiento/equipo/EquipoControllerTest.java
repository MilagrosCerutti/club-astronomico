package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.equipamiento.Tokens;
import ar.edu.utn.frc.club.equipamiento.config.SeguridadConfig;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;

/**
 * Permisos por rol de la matriz del dominio (sección 9) y formato de las respuestas.
 * El manejador de errores de commons llega solo, también en @WebMvcTest (commons 1.0.1, decisión 0004).
 */
@WebMvcTest(EquipoController.class)
@Import(SeguridadConfig.class)
class EquipoControllerTest {

    private static final EquipoDTO DOBSON_A = new EquipoDTO(3L, "Dobson 200 mm A", TipoEquipo.TELESCOPIO,
            EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 12.5, 40.0);

    private static final String CUERPO_VALIDO = """
            { "nombre": "Dobson 200 mm A", "tipo": "TELESCOPIO", "aptitud": "CIELO_PROFUNDO",
              "habilitacionRequerida": "BASICA", "umbralVientoKmh": 20, "horasMantenimiento": 40 }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EquipoService servicio;

    private void assertPermitido(MockHttpServletRequestBuilder pedido, JwtRequestPostProcessor token) throws Exception {
        mvc.perform(pedido.with(token)).andExpect(status().is2xxSuccessful());
    }

    /** El 403 de @PreAuthorize lo responde el manejador global de commons, con el ProblemDetail de A.4. */
    private void assertProhibido(MockHttpServletRequestBuilder pedido, JwtRequestPostProcessor token) throws Exception {
        mvc.perform(pedido.with(token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    /** Test de proveedor (plan 8.1): el JSON tiene exactamente los campos del EquipoDTO de A.3. */
    @Test
    void elEquipoSeRespondeConElJsonDelAnexoA3() throws Exception {
        when(servicio.obtener(3L)).thenReturn(DOBSON_A);

        mvc.perform(get("/api/equipos/3").with(Tokens.socio()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "id": 3,
                          "nombre": "Dobson 200 mm A",
                          "tipo": "TELESCOPIO",
                          "estado": "OPERATIVO",
                          "aptitud": "CIELO_PROFUNDO",
                          "habilitacionRequerida": "BASICA",
                          "umbralVientoKmh": 20.0,
                          "horasUso": 12.5,
                          "horasMantenimiento": 40.0
                        }
                        """, true));
    }

    @Test
    void consultarLoPuedenSocioInstructorYComision() throws Exception {
        when(servicio.listar()).thenReturn(List.of(DOBSON_A));
        when(servicio.obtener(3L)).thenReturn(DOBSON_A);

        for (JwtRequestPostProcessor token : List.of(Tokens.socio(), Tokens.instructor(), Tokens.comision())) {
            assertPermitido(get("/api/equipos"), token);
            assertPermitido(get("/api/equipos/3"), token);
        }
    }

    @Test
    void unVisitanteNoConsultaEquipos() throws Exception {
        assertProhibido(get("/api/equipos"), Tokens.visitante());
        assertProhibido(get("/api/equipos/3"), Tokens.visitante());
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(get("/api/equipos"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verify(servicio, never()).listar();
    }

    @Test
    void equipoInexistenteEs404() throws Exception {
        when(servicio.obtener(99L)).thenThrow(
                new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 99"));

        mvc.perform(get("/api/equipos/99").with(Tokens.socio()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"));
    }

    @Test
    void elInstructorDaDeAltaYRecibeLaUbicacion() throws Exception {
        when(servicio.crear(any())).thenReturn(DOBSON_A);

        mvc.perform(conCuerpo(post("/api/equipos"), CUERPO_VALIDO).with(Tokens.instructor()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/equipos/3"))
                .andExpect(jsonPath("$.estado").value("OPERATIVO"));
    }

    @Test
    void gestionarEquiposEsSoloDelInstructor() throws Exception {
        for (JwtRequestPostProcessor token : List.of(Tokens.socio(), Tokens.comision(), Tokens.visitante())) {
            assertProhibido(conCuerpo(post("/api/equipos"), CUERPO_VALIDO), token);
            assertProhibido(conCuerpo(put("/api/equipos/3"), CUERPO_VALIDO), token);
            assertProhibido(post("/api/equipos/3/mantenimiento/inicio"), token);
            assertProhibido(post("/api/equipos/3/mantenimiento/fin"), token);
            assertProhibido(post("/api/equipos/3/reparacion"), token);
        }
        verify(servicio, never()).crear(any());
    }

    @Test
    void elInstructorModificaYCambiaElEstadoAMano() throws Exception {
        when(servicio.modificar(eq(3L), any())).thenReturn(DOBSON_A);
        when(servicio.iniciarMantenimiento(3L)).thenReturn(DOBSON_A);
        when(servicio.finalizarMantenimiento(3L)).thenReturn(DOBSON_A);
        when(servicio.reparar(3L)).thenReturn(DOBSON_A);

        assertPermitido(conCuerpo(put("/api/equipos/3"), CUERPO_VALIDO), Tokens.instructor());
        assertPermitido(post("/api/equipos/3/mantenimiento/inicio"), Tokens.instructor());
        assertPermitido(post("/api/equipos/3/mantenimiento/fin"), Tokens.instructor());
        assertPermitido(post("/api/equipos/3/reparacion"), Tokens.instructor());
    }

    @Test
    void altaInvalidaEs400ConLosCamposQueFallan() throws Exception {
        mvc.perform(conCuerpo(post("/api/equipos"), """
                        { "nombre": " ", "tipo": "TELESCOPIO", "aptitud": "CIELO_PROFUNDO",
                          "habilitacionRequerida": "BASICA", "umbralVientoKmh": 0 }
                        """).with(Tokens.instructor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(3))
                // commons los ordena por campo (decisión 0022)
                .andExpect(jsonPath("$.errores[0].campo").value("horasMantenimiento"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("es obligatorio"))
                .andExpect(jsonPath("$.errores[1].campo").value("nombre"))
                .andExpect(jsonPath("$.errores[1].mensaje").value("es obligatorio"))
                .andExpect(jsonPath("$.errores[2].campo").value("umbralVientoKmh"))
                .andExpect(jsonPath("$.errores[2].mensaje").value("tiene que ser mayor que 0"));
        verify(servicio, never()).crear(any(EquipoPedido.class));
    }

    @Test
    void modificacionInvalidaEs400ConLosCamposQueFallan() throws Exception {
        mvc.perform(conCuerpo(put("/api/equipos/3"), CUERPO_VALIDO.replace("\"horasMantenimiento\": 40", "\"horasMantenimiento\": -1"))
                        .with(Tokens.instructor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/api/equipos/3"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("horasMantenimiento"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("tiene que ser mayor que 0"));
        verifyNoInteractions(servicio);
    }

    /** El único 400 que pueden dar los endpoints sin cuerpo: commons nombra el parámetro (decisión 0022). */
    @ParameterizedTest
    @ValueSource(strings = { "GET /api/equipos/abc", "PUT /api/equipos/abc", "POST /api/equipos/abc/mantenimiento/inicio",
            "POST /api/equipos/abc/mantenimiento/fin", "POST /api/equipos/abc/reparacion" })
    void unIdQueNoEsUnNumeroEs400ConElCampoId(String pedido) throws Exception {
        String[] partes = pedido.split(" ");
        MockHttpServletRequestBuilder builder = switch (partes[0]) {
            case "GET" -> get(partes[1]);
            case "PUT" -> conCuerpo(put(partes[1]), CUERPO_VALIDO);
            default -> post(partes[1]);
        };
        mvc.perform(builder.with(Tokens.instructor()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("No tiene el tipo esperado"));
        verifyNoInteractions(servicio);
    }

    @Test
    void unEnumQueNoExisteEs400() throws Exception {
        mvc.perform(conCuerpo(post("/api/equipos"), CUERPO_VALIDO.replace("TELESCOPIO", "BINOCULAR"))
                        .with(Tokens.instructor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                // Un cuerpo que no se puede leer no tiene un campo que nombrar: errores va vacío (decisión 0022)
                .andExpect(jsonPath("$.detail").value("El cuerpo del pedido no se puede leer"))
                .andExpect(jsonPath("$.errores.length()").value(0));
    }

    @Test
    void unaTransicionInvalidaEs409() throws Exception {
        when(servicio.reparar(3L)).thenThrow(new ConflictoException("TRANSICION_INVALIDA", "No se puede reparar"));

        mvc.perform(post("/api/equipos/3/reparacion").with(Tokens.instructor()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }
}

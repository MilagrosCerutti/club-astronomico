package ar.edu.utn.frc.club.socios.suspension;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.config.SeguridadConfig;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;

/**
 * GET /api/socios/{id}/suspensiones (Anexo A.5; decisión 0023, punto 1: INSTRUCTOR, COMISION, o SOCIO si es él) con
 * el servicio simulado. En los errores se comparan solo las partes que son contrato. Orden: 401 → 400 → 403 → 404.
 */
@WebMvcTest(SuspensionController.class)
@Import(SeguridadConfig.class)
class SuspensionControllerTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    private static final List<SuspensionDTO> DE_PLENO = List.of(
            new SuspensionDTO(1L, Instant.parse("2026-08-01T00:00:00Z"), Instant.parse("2026-08-31T00:00:00Z"), false),
            new SuspensionDTO(2L, Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-12-15T02:00:00Z"), true));

    private static final String JSON_DE_PLENO = """
            [
              { "id": 1, "desde": "2026-08-01T00:00:00Z", "hasta": "2026-08-31T00:00:00Z", "vigente": false },
              { "id": 2, "desde": "2026-11-15T02:00:00Z", "hasta": "2026-12-15T02:00:00Z", "vigente": true }
            ]
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuspensionService servicio;

    private static MockHttpServletRequestBuilder suspensiones(String id) {
        return get("/api/socios/{id}/suspensiones", id);
    }

    private static String ruta(String id) {
        return "/api/socios/" + id + "/suspensiones";
    }

    private void esperarJson(ResultActions resultado, String esperado) throws Exception {
        String cuerpo = resultado.andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals(esperado, cuerpo, true);
    }

    private ResultActions esperarError(ResultActions resultado, int estado, String tipo, String titulo, String codigo,
                                       String id) throws Exception {
        return resultado.andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/" + tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.instance").value(ruta(id)));
    }

    private void esperar403(ResultActions resultado, String id) throws Exception {
        esperarError(resultado, 403, "prohibido", "Acceso prohibido", "PROHIBIDO", id);
        verifyNoInteractions(servicio);
    }

    private void esperar400DelId(ResultActions resultado, String id) throws Exception {
        esperarError(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION", id)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verifyNoInteractions(servicio);
    }

    private void esperar401(ResultActions resultado, String id) throws Exception {
        esperarError(resultado, 401, "no-autenticado", "No autenticado", "NO_AUTENTICADO", id)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        verifyNoInteractions(servicio);
    }

    @Test
    void conComisionResponde200ConLaLista() throws Exception {
        given(servicio.listarDe(PLENO)).willReturn(DE_PLENO);

        esperarJson(mvc.perform(suspensiones(PLENO).with(Tokens.comision())), JSON_DE_PLENO);
    }

    /** Decisión 0023, punto 1: A.5 no lo nombraba, pero el dominio (§9) le da a INSTRUCTOR "Todos". */
    @Test
    void conInstructorResponde200() throws Exception {
        given(servicio.listarDe(PLENO)).willReturn(DE_PLENO);

        esperarJson(mvc.perform(suspensiones(PLENO).with(Tokens.instructor())), JSON_DE_PLENO);
    }

    @Test
    void conSocioSobreSiMismoResponde200() throws Exception {
        given(servicio.listarDe(PLENO)).willReturn(DE_PLENO);

        esperarJson(mvc.perform(suspensiones(PLENO).with(Tokens.socio(PLENO))), JSON_DE_PLENO);
    }

    @Test
    void conSocioSobreOtroSocioResponde403() throws Exception {
        esperar403(mvc.perform(suspensiones(INICIAL).with(Tokens.socio(PLENO))), INICIAL);
    }

    /** El mismo 403 aunque el id no sea de un socio: no revela qué socios existen. */
    @Test
    void conSocioSobreUnIdQueNoEsSocioResponde403YNo404() throws Exception {
        esperar403(mvc.perform(suspensiones(NO_SOCIO).with(Tokens.socio(PLENO))), NO_SOCIO);
    }

    @Test
    void conVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(suspensiones(PLENO).with(Tokens.visitante())), PLENO);
    }

    @Test
    void conServicioResponde403() throws Exception {
        esperar403(mvc.perform(suspensiones(PLENO).with(Tokens.servicio())), PLENO);
    }

    @Test
    void deUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.listarDe(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperarError(mvc.perform(suspensiones(NO_SOCIO).with(Tokens.comision())), 404, "no-encontrado",
                "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", NO_SOCIO);
    }

    @Test
    void conIdInvalidoResponde400() throws Exception {
        esperar400DelId(mvc.perform(suspensiones("no-es-un-uuid").with(Tokens.comision())), "no-es-un-uuid");
    }

    /** El 400 va antes que el 403. */
    @Test
    void conIdInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelId(mvc.perform(suspensiones("no-es-un-uuid").with(Tokens.visitante())), "no-es-un-uuid");
    }

    @Test
    void sinTokenResponde401() throws Exception {
        esperar401(mvc.perform(suspensiones(PLENO)), PLENO);
    }

    /** El 401 va antes que el 400. */
    @Test
    void sinTokenYConIdInvalidoResponde401() throws Exception {
        esperar401(mvc.perform(suspensiones("no-es-un-uuid")), "no-es-un-uuid");
    }
}

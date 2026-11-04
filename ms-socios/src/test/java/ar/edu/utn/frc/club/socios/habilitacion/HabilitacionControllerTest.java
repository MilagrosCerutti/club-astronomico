package ar.edu.utn.frc.club.socios.habilitacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionService.Resultado;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionPedido;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;

/**
 * Habilitaciones con el servicio simulado (Anexo A.5; decisión 0023). GET /api/socios/{id}/habilitaciones: INSTRUCTOR,
 * COMISION, o SOCIO si es él. POST /api/habilitaciones: solo INSTRUCTOR. En los errores se comparan solo las partes que
 * son contrato. Orden: 401 → 400 → 403 → 404.
 */
@WebMvcTest(HabilitacionController.class)
@Import(SeguridadConfig.class)
class HabilitacionControllerTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    private static final List<HabilitacionDTO> DE_PLENO = List.of(
            new HabilitacionDTO(2L, PLENO, TipoHabilitacion.BASICA, Instant.parse("2026-01-10T15:00:00Z")));

    private static final String JSON_DE_PLENO = """
            [
              { "id": 2, "socioId": "22222222-2222-2222-2222-222222222222", "tipo": "BASICA",
                "fecha": "2026-01-10T15:00:00Z" }
            ]
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HabilitacionService servicio;

    private static MockHttpServletRequestBuilder habilitaciones(String id) {
        return get("/api/socios/{id}/habilitaciones", id);
    }

    private static String ruta(String id) {
        return "/api/socios/" + id + "/habilitaciones";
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

        esperarJson(mvc.perform(habilitaciones(PLENO).with(Tokens.comision())), JSON_DE_PLENO);
    }

    @Test
    void conInstructorResponde200() throws Exception {
        given(servicio.listarDe(PLENO)).willReturn(DE_PLENO);

        esperarJson(mvc.perform(habilitaciones(PLENO).with(Tokens.instructor())), JSON_DE_PLENO);
    }

    @Test
    void conSocioSobreSiMismoResponde200() throws Exception {
        given(servicio.listarDe(PLENO)).willReturn(DE_PLENO);

        esperarJson(mvc.perform(habilitaciones(PLENO).with(Tokens.socio(PLENO))), JSON_DE_PLENO);
    }

    @Test
    void conSocioSobreOtroSocioResponde403() throws Exception {
        esperar403(mvc.perform(habilitaciones(INICIAL).with(Tokens.socio(PLENO))), INICIAL);
    }

    /** El mismo 403 aunque el id no sea de un socio: no revela qué socios existen. */
    @Test
    void conSocioSobreUnIdQueNoEsSocioResponde403YNo404() throws Exception {
        esperar403(mvc.perform(habilitaciones(NO_SOCIO).with(Tokens.socio(PLENO))), NO_SOCIO);
    }

    @Test
    void conVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(habilitaciones(PLENO).with(Tokens.visitante())), PLENO);
    }

    @Test
    void conServicioResponde403() throws Exception {
        esperar403(mvc.perform(habilitaciones(PLENO).with(Tokens.servicio())), PLENO);
    }

    @Test
    void deUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.listarDe(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperarError(mvc.perform(habilitaciones(NO_SOCIO).with(Tokens.comision())), 404, "no-encontrado",
                "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", NO_SOCIO);
    }

    @Test
    void conIdInvalidoResponde400() throws Exception {
        esperar400DelId(mvc.perform(habilitaciones("no-es-un-uuid").with(Tokens.comision())), "no-es-un-uuid");
    }

    /** El 400 va antes que el 403. */
    @Test
    void conIdInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelId(mvc.perform(habilitaciones("no-es-un-uuid").with(Tokens.visitante())), "no-es-un-uuid");
    }

    @Test
    void sinTokenResponde401() throws Exception {
        esperar401(mvc.perform(habilitaciones(PLENO)), PLENO);
    }

    /** El 401 va antes que el 400. */
    @Test
    void sinTokenYConIdInvalidoResponde401() throws Exception {
        esperar401(mvc.perform(habilitaciones("no-es-un-uuid")), "no-es-un-uuid");
    }

    // POST /api/habilitaciones (decisión 0023, puntos 4, 7 y 8)

    private static final String OTORGAR = "/api/habilitaciones";

    private static final String BASICA_A_PLENO = """
            { "socioId": "22222222-2222-2222-2222-222222222222", "tipo": "BASICA" }
            """;

    private static final HabilitacionDTO BASICA_DE_PLENO =
            new HabilitacionDTO(2L, PLENO, TipoHabilitacion.BASICA, Instant.parse("2026-11-20T18:30:00Z"));

    private static MockHttpServletRequestBuilder otorgar(String cuerpo) {
        return post(OTORGAR).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    /** Las partes del ProblemDetail que son contrato, con instance /api/habilitaciones. */
    private ResultActions esperarErrorAlOtorgar(ResultActions resultado, int estado, String tipo, String titulo,
                                                String codigo) throws Exception {
        return resultado.andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/" + tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.instance").value(OTORGAR));
    }

    private ResultActions esperar400AlOtorgar(ResultActions resultado) throws Exception {
        return esperarErrorAlOtorgar(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION");
    }

    private void esperar400DelCampoAlOtorgar(ResultActions resultado, String campo) throws Exception {
        esperar400AlOtorgar(resultado)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value(campo));
        verifyNoInteractions(servicio);
    }

    /** 201 con la habilitación y sin Location: no hay un GET de una habilitación sola (0023, punto 8). */
    @Test
    void otorgarConInstructorResponde201SinLocation() throws Exception {
        given(servicio.otorgar(new HabilitacionPedido(PLENO, TipoHabilitacion.BASICA)))
                .willReturn(new Resultado(BASICA_DE_PLENO, true));

        String cuerpo = mvc.perform(otorgar(BASICA_A_PLENO).with(Tokens.instructor()))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals("""
                { "id": 2, "socioId": "22222222-2222-2222-2222-222222222222", "tipo": "BASICA",
                  "fecha": "2026-11-20T18:30:00Z" }
                """, cuerpo, true);
    }

    /** Ya tenía una que la incluye: 200 con esa (0023, punto 7). */
    @Test
    void otorgarUnaQueYaTieneResponde200ConLaExistente() throws Exception {
        given(servicio.otorgar(new HabilitacionPedido(PLENO, TipoHabilitacion.BASICA)))
                .willReturn(new Resultado(BASICA_DE_PLENO, false));

        mvc.perform(otorgar(BASICA_A_PLENO).with(Tokens.instructor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2));
    }

    /** Otorgar es solo del INSTRUCTOR (dominio, §9): ni COMISION, que solo consulta. */
    @ParameterizedTest
    @ValueSource(strings = {"COMISION", "SOCIO", "VISITANTE", "SERVICIO"})
    void otorgarConOtroRolQueNoEsInstructorResponde403(String rol) throws Exception {
        esperarErrorAlOtorgar(mvc.perform(otorgar(BASICA_A_PLENO).with(Tokens.con(PLENO, rol))), 403, "prohibido",
                "Acceso prohibido", "PROHIBIDO");
        verifyNoInteractions(servicio);
    }

    @Test
    void otorgarSinSocioIdResponde400ConEseCampo() throws Exception {
        esperar400DelCampoAlOtorgar(mvc.perform(otorgar("{ \"tipo\": \"BASICA\" }").with(Tokens.instructor())),
                "socioId");
    }

    /** @NotNull + @IdSocio: un socioId vacío o mal formado da un solo error. */
    @ParameterizedTest
    @ValueSource(strings = {"", "no-es-un-uuid", "22222222-2222-2222-2222-22222222222A"})
    void otorgarConUnSocioIdInvalidoResponde400ConUnSoloError(String socioId) throws Exception {
        esperar400DelCampoAlOtorgar(mvc.perform(otorgar("{ \"socioId\": \"%s\", \"tipo\": \"BASICA\" }"
                .formatted(socioId)).with(Tokens.instructor())), "socioId");
    }

    @Test
    void otorgarSinTipoResponde400ConEseCampo() throws Exception {
        esperar400DelCampoAlOtorgar(mvc.perform(otorgar("{ \"socioId\": \"%s\" }".formatted(PLENO))
                .with(Tokens.instructor())), "tipo");
    }

    /** Un tipo que no existe no se puede leer: 400, sin mirar errores (cambia entre commons 1.1.0 y 1.1.1). */
    @Test
    void otorgarConTipoDesconocidoResponde400() throws Exception {
        esperar400AlOtorgar(mvc.perform(otorgar("{ \"socioId\": \"%s\", \"tipo\": \"EXPERTA\" }".formatted(PLENO))
                .with(Tokens.instructor())));
        verifyNoInteractions(servicio);
    }

    @Test
    void otorgarAUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.otorgar(any())).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperarErrorAlOtorgar(mvc.perform(otorgar("{ \"socioId\": \"%s\", \"tipo\": \"BASICA\" }".formatted(NO_SOCIO))
                .with(Tokens.instructor())), 404, "no-encontrado", "Recurso no encontrado", "SOCIO_NO_ENCONTRADO");
    }

    /** El 400 va antes que el 403: el cuerpo se valida antes de mirar el rol. */
    @Test
    void otorgarConCuerpoInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelCampoAlOtorgar(mvc.perform(otorgar("{ \"tipo\": \"BASICA\" }").with(Tokens.visitante())),
                "socioId");
    }

    /** El 401 va antes que el 400. */
    @Test
    void otorgarSinTokenYConCuerpoInvalidoResponde401() throws Exception {
        esperarErrorAlOtorgar(mvc.perform(otorgar("{}")), 401, "no-autenticado", "No autenticado", "NO_AUTENTICADO")
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        verifyNoInteractions(servicio);
    }
}

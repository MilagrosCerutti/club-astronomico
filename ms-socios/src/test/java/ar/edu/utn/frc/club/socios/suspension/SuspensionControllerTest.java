package ar.edu.utn.frc.club.socios.suspension;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.config.SeguridadConfig;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionPedido;

/**
 * Suspensiones de un socio (Anexo A.5; decisión 0023) con el servicio simulado. GET: INSTRUCTOR, COMISION, o SOCIO si
 * es él (0023, punto 1). POST y DELETE: solo COMISION. En los errores se comparan solo las partes que son contrato; en
 * los 400 que no son de un campo (la excepción de FranjaHoraria y un sid que no es número) no se mira errores, así el
 * test sirve con commons 1.1.0 (sin errores) y con 1.1.1 (errores vacío).
 */
@WebMvcTest(SuspensionController.class)
@Import(SeguridadConfig.class)
class SuspensionControllerTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    private static final Instant DESDE = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant HASTA = Instant.parse("2026-12-15T02:00:00Z");

    private static final List<SuspensionDTO> DE_PLENO = List.of(
            new SuspensionDTO(1L, Instant.parse("2026-08-01T00:00:00Z"), Instant.parse("2026-08-31T00:00:00Z"), null,
                    false),
            new SuspensionDTO(2L, DESDE, HASTA, null, true),
            new SuspensionDTO(3L, DESDE, HASTA, Instant.parse("2026-11-18T00:00:00Z"), false));

    private static final String JSON_DE_PLENO = """
            [
              { "id": 1, "desde": "2026-08-01T00:00:00Z", "hasta": "2026-08-31T00:00:00Z", "levantadaEn": null,
                "vigente": false },
              { "id": 2, "desde": "2026-11-15T02:00:00Z", "hasta": "2026-12-15T02:00:00Z", "levantadaEn": null,
                "vigente": true },
              { "id": 3, "desde": "2026-11-15T02:00:00Z", "hasta": "2026-12-15T02:00:00Z",
                "levantadaEn": "2026-11-18T00:00:00Z", "vigente": false }
            ]
            """;

    private static final String CUERPO = """
            { "desde": "2026-11-15T02:00:00Z", "hasta": "2026-12-15T02:00:00Z" }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SuspensionService servicio;

    private static MockHttpServletRequestBuilder suspensiones(String id) {
        return get("/api/socios/{id}/suspensiones", id);
    }

    private static MockHttpServletRequestBuilder suspender(String id, String cuerpo) {
        return post("/api/socios/{id}/suspensiones", id).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private static MockHttpServletRequestBuilder levantar(String id, String sid) {
        return delete("/api/socios/{id}/suspensiones/{sid}", id, sid);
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
                                       String ruta) throws Exception {
        return resultado.andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/" + tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.instance").value(ruta));
    }

    private void esperar403(ResultActions resultado, String ruta) throws Exception {
        esperarError(resultado, 403, "prohibido", "Acceso prohibido", "PROHIBIDO", ruta);
        verifyNoInteractions(servicio);
    }

    /** Un 400 sin mirar errores: lo que es igual en commons 1.1.0 y 1.1.1. */
    private ResultActions esperar400(ResultActions resultado, String ruta) throws Exception {
        return esperarError(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION", ruta);
    }

    private void esperar400DelCampo(ResultActions resultado, String ruta, String campo) throws Exception {
        esperar400(resultado, ruta)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value(campo));
        verifyNoInteractions(servicio);
    }

    private void esperar404(ResultActions resultado, String codigo, String ruta) throws Exception {
        esperarError(resultado, 404, "no-encontrado", "Recurso no encontrado", codigo, ruta);
    }

    private void esperar401(ResultActions resultado, String ruta) throws Exception {
        esperarError(resultado, 401, "no-autenticado", "No autenticado", "NO_AUTENTICADO", ruta)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        verifyNoInteractions(servicio);
    }

    // GET /api/socios/{id}/suspensiones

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
        esperar403(mvc.perform(suspensiones(INICIAL).with(Tokens.socio(PLENO))), ruta(INICIAL));
    }

    /** El mismo 403 aunque el id no sea de un socio: no revela qué socios existen. */
    @Test
    void conSocioSobreUnIdQueNoEsSocioResponde403YNo404() throws Exception {
        esperar403(mvc.perform(suspensiones(NO_SOCIO).with(Tokens.socio(PLENO))), ruta(NO_SOCIO));
    }

    @Test
    void conVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(suspensiones(PLENO).with(Tokens.visitante())), ruta(PLENO));
    }

    @Test
    void conServicioResponde403() throws Exception {
        esperar403(mvc.perform(suspensiones(PLENO).with(Tokens.servicio())), ruta(PLENO));
    }

    @Test
    void deUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.listarDe(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(suspensiones(NO_SOCIO).with(Tokens.comision())), "SOCIO_NO_ENCONTRADO", ruta(NO_SOCIO));
    }

    @Test
    void conIdInvalidoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(suspensiones("no-es-un-uuid").with(Tokens.comision())), ruta("no-es-un-uuid"),
                "id");
    }

    /** El 400 va antes que el 403. */
    @Test
    void conIdInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelCampo(mvc.perform(suspensiones("no-es-un-uuid").with(Tokens.visitante())),
                ruta("no-es-un-uuid"), "id");
    }

    @Test
    void sinTokenResponde401() throws Exception {
        esperar401(mvc.perform(suspensiones(PLENO)), ruta(PLENO));
    }

    /** El 401 va antes que el 400. */
    @Test
    void sinTokenYConIdInvalidoResponde401() throws Exception {
        esperar401(mvc.perform(suspensiones("no-es-un-uuid")), ruta("no-es-un-uuid"));
    }

    // POST /api/socios/{id}/suspensiones

    /** 201 con la suspensión y sin Location: no hay un GET de una suspensión sola (decisión 0023, punto 8). */
    @Test
    void suspenderConComisionResponde201SinLocation() throws Exception {
        given(servicio.suspender(PLENO, new SuspensionPedido(DESDE, HASTA)))
                .willReturn(new SuspensionDTO(8L, DESDE, HASTA, null, true));

        String cuerpo = mvc.perform(suspender(PLENO, CUERPO).with(Tokens.comision()))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals("""
                { "id": 8, "desde": "2026-11-15T02:00:00Z", "hasta": "2026-12-15T02:00:00Z", "levantadaEn": null,
                  "vigente": true }
                """, cuerpo, true);
    }

    /** Solo COMISION: tampoco el SOCIO sobre sí mismo, ni INSTRUCTOR, que solo consulta. */
    @ParameterizedTest
    @ValueSource(strings = {"INSTRUCTOR", "SOCIO", "VISITANTE", "SERVICIO"})
    void suspenderConOtroRolQueNoEsComisionResponde403(String rol) throws Exception {
        esperar403(mvc.perform(suspender(PLENO, CUERPO).with(Tokens.con(PLENO, rol))), ruta(PLENO));
    }

    @Test
    void suspenderSinDesdeResponde400ConEseCampo() throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, "{ \"hasta\": \"2026-12-15T02:00:00Z\" }")
                .with(Tokens.comision())), ruta(PLENO), "desde");
    }

    @Test
    void suspenderSinHastaResponde400ConEseCampo() throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, "{ \"desde\": \"2026-11-15T02:00:00Z\" }")
                .with(Tokens.comision())), ruta(PLENO), "hasta");
    }

    /**
     * SuspensionPedido.isDesdeAnteriorAHasta le pregunta a FranjaHoraria: desde == hasta (el valor límite) y desde
     * posterior a hasta dan 400 con el campo "desdeAnteriorAHasta", sin llegar al servicio.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "{ \"desde\": \"2026-11-15T02:00:00Z\", \"hasta\": \"2026-11-15T02:00:00Z\" }",
            "{ \"desde\": \"2026-12-15T02:00:00Z\", \"hasta\": \"2026-11-15T02:00:00Z\" }"})
    void suspenderConDesdeQueNoEsAnteriorAHastaResponde400ConElCampoDesdeAnteriorAHasta(String cuerpo)
            throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, cuerpo).with(Tokens.comision())), ruta(PLENO),
                "desdeAnteriorAHasta");
    }

    /** Decisión 0023, punto 9: el 400 de la franja va antes que el 403, porque se valida con el cuerpo. */
    @Test
    void suspenderConDesdeIgualAHastaYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, """
                { "desde": "2026-11-15T02:00:00Z", "hasta": "2026-11-15T02:00:00Z" }
                """).with(Tokens.visitante())), ruta(PLENO), "desdeAnteriorAHasta");
    }

    /** Con desde en null, isDesdeAnteriorAHasta devuelve true: un solo error, el del @NotNull. */
    @Test
    void suspenderConDesdeNullDaUnSoloError() throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, """
                { "desde": null, "hasta": "2026-12-15T02:00:00Z" }
                """).with(Tokens.comision())), ruta(PLENO), "desde");
    }

    /** Sin los dos: dos errores (uno por campo), no tres. */
    @Test
    void suspenderSinDesdeNiHastaDaDosErrores() throws Exception {
        esperar400(mvc.perform(suspender(PLENO, "{}").with(Tokens.comision())), ruta(PLENO))
                .andExpect(jsonPath("$.errores.length()").value(2))
                .andExpect(jsonPath("$.errores[*].campo").value(containsInAnyOrder("desde", "hasta")));
        verifyNoInteractions(servicio);
    }

    /**
     * La red de seguridad del servicio: si FranjaHoraria lanzara su excepción ahí, el manejador de commons igual
     * responde 400 VALIDACION. Sin mirar errores (cambia entre commons 1.1.0 y 1.1.1).
     */
    @Test
    void siElServicioRechazaLaFranjaResponde400() throws Exception {
        given(servicio.suspender(any(), any())).willThrow(new FranjaHorariaInvalidaException("desde igual a hasta"));

        esperar400(mvc.perform(suspender(PLENO, CUERPO).with(Tokens.comision())), ruta(PLENO));
    }

    @Test
    void suspenderConIdInvalidoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(suspender("no-es-un-uuid", CUERPO).with(Tokens.comision())),
                ruta("no-es-un-uuid"), "id");
    }

    /** El 400 del cuerpo va antes que el 403. */
    @Test
    void suspenderSinDesdeYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelCampo(mvc.perform(suspender(PLENO, "{ \"hasta\": \"2026-12-15T02:00:00Z\" }")
                .with(Tokens.visitante())), ruta(PLENO), "desde");
    }

    @Test
    void suspenderAUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.suspender(any(), any())).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(suspender(NO_SOCIO, CUERPO).with(Tokens.comision())), "SOCIO_NO_ENCONTRADO",
                ruta(NO_SOCIO));
    }

    @Test
    void suspenderSinTokenYConCuerpoInvalidoResponde401() throws Exception {
        esperar401(mvc.perform(suspender(PLENO, "{}")), ruta(PLENO));
    }

    // DELETE /api/socios/{id}/suspensiones/{sid}

    /** La levanta (decisión 0023, punto 6): 204 sin cuerpo. */
    @Test
    void levantarConComisionResponde204SinCuerpo() throws Exception {
        mvc.perform(levantar(PLENO, "5").with(Tokens.comision()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(servicio).levantar(PLENO, 5L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSTRUCTOR", "SOCIO", "VISITANTE", "SERVICIO"})
    void levantarConOtroRolQueNoEsComisionResponde403(String rol) throws Exception {
        esperar403(mvc.perform(levantar(PLENO, "5").with(Tokens.con(PLENO, rol))), ruta(PLENO) + "/5");
    }

    @Test
    void levantarDeUnoQueNoEsSocioResponde404() throws Exception {
        willThrow(new SocioNoEncontradoException(NO_SOCIO)).given(servicio).levantar(anyString(), anyLong());

        esperar404(mvc.perform(levantar(NO_SOCIO, "5").with(Tokens.comision())), "SOCIO_NO_ENCONTRADO",
                ruta(NO_SOCIO) + "/5");
    }

    @Test
    void levantarUnaSuspensionQueNoEsDelSocioResponde404SuspensionNoEncontrada() throws Exception {
        willThrow(new SuspensionNoEncontradaException(PLENO, 99L)).given(servicio).levantar(PLENO, 99L);

        esperar404(mvc.perform(levantar(PLENO, "99").with(Tokens.comision())), "SUSPENSION_NO_ENCONTRADA",
                ruta(PLENO) + "/99");
    }

    /** Un sid que no es número: 400 por tipo incorrecto, y desde commons 1.1.1 errores nombra el parámetro. */
    @Test
    void levantarConUnSidQueNoEsNumeroResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(levantar(PLENO, "abc").with(Tokens.comision())), ruta(PLENO) + "/abc", "sid");
        verifyNoInteractions(servicio);
    }

    @Test
    void levantarConIdInvalidoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(levantar("no-es-un-uuid", "5").with(Tokens.comision())),
                ruta("no-es-un-uuid") + "/5", "id");
    }

    @Test
    void levantarSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(levantar(PLENO, "5")), ruta(PLENO) + "/5");
    }
}

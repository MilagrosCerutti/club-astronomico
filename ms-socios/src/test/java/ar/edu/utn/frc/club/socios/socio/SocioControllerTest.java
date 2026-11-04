package ar.edu.utn.frc.club.socios.socio;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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

import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.config.SeguridadConfig;
import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;

/**
 * GET /api/socios, /api/socios/{id} y /api/socios/yo (Anexo A.5; decisión 0022) con el servicio simulado.
 * Los 200 se comparan enteros; en los errores, solo las partes que son contrato (status, type, title, codigo,
 * instance y el campo de errores): el detail es texto para personas. Orden de los controles: 401 → 400 → 403 → 404.
 */
@WebMvcTest(SocioController.class)
@Import(SeguridadConfig.class)
class SocioControllerTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    private static final SocioDTO DTO_PLENO =
            new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);
    private static final SocioDTO DTO_INACTIVO =
            new SocioDTO(INACTIVO, "Socio Inactivo", CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true);

    private static final String JSON_PLENO = """
            {
              "id": "22222222-2222-2222-2222-222222222222",
              "nombre": "Socio Pleno",
              "categoria": "PLENO",
              "estado": "ACTIVO",
              "cuotaAlDia": true
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SocioService servicio;

    private void esperarJson(ResultActions resultado, String esperado) throws Exception {
        String cuerpo = resultado.andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals(esperado, cuerpo, true);
    }

    /** Las partes del ProblemDetail que son contrato. */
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

    private ResultActions esperar401(ResultActions resultado, String ruta) throws Exception {
        return esperarError(resultado, 401, "no-autenticado", "No autenticado", "NO_AUTENTICADO", ruta)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    private void esperar403(ResultActions resultado, String ruta) throws Exception {
        esperarError(resultado, 403, "prohibido", "Acceso prohibido", "PROHIBIDO", ruta);
    }

    private void esperar400DelId(ResultActions resultado, String id) throws Exception {
        esperarError(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION", "/api/socios/" + id)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
    }

    // GET /api/socios

    @Test
    void listarConComisionResponde200ConTodos() throws Exception {
        given(servicio.listar()).willReturn(List.of(DTO_PLENO, DTO_INACTIVO));

        esperarJson(mvc.perform(get("/api/socios").with(Tokens.comision())), """
                [
                  { "id": "22222222-2222-2222-2222-222222222222", "nombre": "Socio Pleno",
                    "categoria": "PLENO", "estado": "ACTIVO", "cuotaAlDia": true },
                  { "id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "nombre": "Socio Inactivo",
                    "categoria": "PLENO", "estado": "INACTIVO", "cuotaAlDia": true }
                ]
                """);
    }

    @Test
    void listarConInstructorResponde200() throws Exception {
        given(servicio.listar()).willReturn(List.of(DTO_PLENO));

        esperarJson(mvc.perform(get("/api/socios").with(Tokens.instructor())), "[" + JSON_PLENO + "]");
    }

    @Test
    void listarConSocioResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios").with(Tokens.socio(PLENO))), "/api/socios");
        verifyNoInteractions(servicio);
    }

    @Test
    void listarConVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios").with(Tokens.visitante())), "/api/socios");
        verifyNoInteractions(servicio);
    }

    @Test
    void listarSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(get("/api/socios")), "/api/socios");
        verifyNoInteractions(servicio);
    }

    // GET /api/socios/{id}

    @Test
    void obtenerConComisionResponde200() throws Exception {
        given(servicio.obtener(PLENO)).willReturn(DTO_PLENO);

        esperarJson(mvc.perform(get("/api/socios/{id}", PLENO).with(Tokens.comision())), JSON_PLENO);
    }

    @Test
    void obtenerConInstructorResponde200() throws Exception {
        given(servicio.obtener(PLENO)).willReturn(DTO_PLENO);

        esperarJson(mvc.perform(get("/api/socios/{id}", PLENO).with(Tokens.instructor())), JSON_PLENO);
    }

    /** A.5 no le da esta ruta al SOCIO, ni para sí mismo: usa /yo. */
    @Test
    void obtenerConSocioAunqueSeaElPropioResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios/{id}", PLENO).with(Tokens.socio(PLENO))), "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    @Test
    void obtenerConVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios/{id}", PLENO).with(Tokens.visitante())), "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    @Test
    void obtenerUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.obtener(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperarError(mvc.perform(get("/api/socios/{id}", NO_SOCIO).with(Tokens.comision())), 404, "no-encontrado",
                "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", "/api/socios/" + NO_SOCIO);
    }

    @Test
    void obtenerSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(get("/api/socios/{id}", PLENO)), "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    /** Valores límite del patrón de @IdSocio (decisión 0022, punto 2). Ninguno llega al servicio. */
    @ParameterizedTest
    @ValueSource(strings = {
            "AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA",   // mayúsculas: nunca coincidiría con un sub de Keycloak
            "22222222-2222-2222-2222-22222222222",    // 35 caracteres
            "22222222-2222-2222-2222-2222222222222",  // 37 caracteres
            "22222222222222222222222222222222",       // sin guiones
            "g2222222-2222-2222-2222-222222222222"})  // una letra que no es hexadecimal
    void obtenerConUnIdQueNoEsUnUuidEnMinusculasResponde400(String id) throws Exception {
        esperar400DelId(mvc.perform(get("/api/socios/{id}", id).with(Tokens.comision())), id);
        verifyNoInteractions(servicio);
    }

    /** Control del patrón: las letras hexadecimales en minúsculas pasan. */
    @Test
    void obtenerConLetrasHexadecimalesEnMinusculasPasaElPatron() throws Exception {
        given(servicio.obtener(INACTIVO)).willReturn(DTO_INACTIVO);

        mvc.perform(get("/api/socios/{id}", INACTIVO).with(Tokens.comision())).andExpect(status().isOk());
    }

    /** El 400 va antes que el 403: un id mal formado no llega a mirar el rol. */
    @Test
    void obtenerConIdInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelId(mvc.perform(get("/api/socios/{id}", "no-es-un-uuid").with(Tokens.visitante())),
                "no-es-un-uuid");
        verifyNoInteractions(servicio);
    }

    /** El 401 va antes que el 400: sin token, el id mal formado ni se mira. */
    @Test
    void obtenerSinTokenYConIdInvalidoResponde401YNo400() throws Exception {
        esperar401(mvc.perform(get("/api/socios/{id}", "no-es-un-uuid")), "/api/socios/no-es-un-uuid");
        verifyNoInteractions(servicio);
    }

    // GET /api/socios/yo

    @Test
    void yoConSocioResponde200ConElSocioDeSuToken() throws Exception {
        given(servicio.obtener(PLENO)).willReturn(DTO_PLENO);

        esperarJson(mvc.perform(get("/api/socios/yo").with(Tokens.socio(PLENO))), JSON_PLENO);
    }

    /** Un usuario con rol SOCIO en Keycloak que COMISION todavía no dio de alta (decisión 0022, punto 3). */
    @Test
    void yoConSocioSinFilaResponde404() throws Exception {
        given(servicio.obtener(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperarError(mvc.perform(get("/api/socios/yo").with(Tokens.socio(NO_SOCIO))), 404, "no-encontrado",
                "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", "/api/socios/yo");
    }

    @Test
    void yoConComisionResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios/yo").with(Tokens.comision())), "/api/socios/yo");
        verifyNoInteractions(servicio);
    }

    @Test
    void yoConInstructorResponde403() throws Exception {
        esperar403(mvc.perform(get("/api/socios/yo").with(Tokens.instructor())), "/api/socios/yo");
        verifyNoInteractions(servicio);
    }

    @Test
    void yoSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(get("/api/socios/yo")), "/api/socios/yo");
        verifyNoInteractions(servicio);
    }
}

package ar.edu.utn.frc.club.socios.socio;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import ar.edu.utn.frc.club.socios.socio.dto.CategoriaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.CuotaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioAltaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;
import ar.edu.utn.frc.club.socios.socio.dto.SocioModificacionPedido;

/**
 * Endpoints públicos de socios (Anexo A.5; decisión 0023) con el servicio simulado.
 * Los 200 y 201 se comparan enteros; en los errores, solo las partes que son contrato (status, type, title, codigo,
 * instance y el campo de errores): el detail es texto para personas. Orden de los controles: 401 → 400 → 403 → 404
 * → 409.
 */
@WebMvcTest(SocioController.class)
@Import(SeguridadConfig.class)
class SocioControllerTest {

    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;
    /** Un sub que todavía no es socio, para el alta. */
    private static final String NUEVO = "12345678-90ab-cdef-1234-567890abcdef";

    private static final SocioDTO DTO_PLENO =
            new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);
    private static final SocioDTO DTO_INACTIVO =
            new SocioDTO(INACTIVO, "Socio Inactivo", CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true);
    private static final SocioDTO DTO_NUEVO =
            new SocioDTO(NUEVO, "Socio Nuevo", CategoriaSocio.INICIAL, EstadoSocio.ACTIVO, true);

    private static final String JSON_PLENO = """
            {
              "id": "22222222-2222-2222-2222-222222222222",
              "nombre": "Socio Pleno",
              "categoria": "PLENO",
              "estado": "ACTIVO",
              "cuotaAlDia": true
            }
            """;

    private static final String ALTA = """
            { "id": "12345678-90ab-cdef-1234-567890abcdef", "nombre": "Socio Nuevo",
              "categoria": "INICIAL", "cuotaAlDia": true }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SocioService servicio;

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private static MockHttpServletRequestBuilder alta(String cuerpo) {
        return conCuerpo(post("/api/socios"), cuerpo);
    }

    private static MockHttpServletRequestBuilder modificacion(String id, String cuerpo) {
        return conCuerpo(put("/api/socios/{id}", id), cuerpo);
    }

    private static MockHttpServletRequestBuilder cuota(String id, String cuerpo) {
        return conCuerpo(patch("/api/socios/{id}/cuota", id), cuerpo);
    }

    private static MockHttpServletRequestBuilder categoria(String id, String cuerpo) {
        return conCuerpo(patch("/api/socios/{id}/categoria", id), cuerpo);
    }

    private static String json(ResultActions resultado) throws Exception {
        return resultado.andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void esperarJson(ResultActions resultado, String esperado) throws Exception {
        JSONAssert.assertEquals(esperado, json(resultado.andExpect(status().isOk())), true);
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

    private ResultActions esperar400(ResultActions resultado, String ruta) throws Exception {
        return esperarError(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION", ruta);
    }

    /** Falla la validación de un campo: errores trae solo ese. */
    private void esperar400DelCampo(ResultActions resultado, String ruta, String campo) throws Exception {
        esperar400(resultado, ruta)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value(campo));
    }

    private void esperar400DelId(ResultActions resultado, String id) throws Exception {
        esperar400DelCampo(resultado, "/api/socios/" + id, "id");
    }

    private void esperar404(ResultActions resultado, String ruta) throws Exception {
        esperarError(resultado, 404, "no-encontrado", "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", ruta);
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

        esperar404(mvc.perform(get("/api/socios/{id}", NO_SOCIO).with(Tokens.comision())), "/api/socios/" + NO_SOCIO);
    }

    @Test
    void obtenerSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(get("/api/socios/{id}", PLENO)), "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    /** Valores límite del patrón de @IdSocio (decisión 0023, punto 2). Ninguno llega al servicio. */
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

    /** Un usuario con rol SOCIO en Keycloak que COMISION todavía no dio de alta (decisión 0023, punto 3). */
    @Test
    void yoConSocioSinFilaResponde404() throws Exception {
        given(servicio.obtener(NO_SOCIO)).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(get("/api/socios/yo").with(Tokens.socio(NO_SOCIO))), "/api/socios/yo");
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

    // POST /api/socios

    /**
     * 201 con el socio y un Location relativo (decisión 0023, punto 8). Si se armara con la URL del pedido, acá
     * saldría "http://localhost/api/socios/..." y, por el Gateway, el host interno de ms-socios.
     */
    @Test
    void altaConComisionResponde201ConLocationRelativo() throws Exception {
        given(servicio.crear(new SocioAltaPedido(NUEVO, "Socio Nuevo", CategoriaSocio.INICIAL, true)))
                .willReturn(DTO_NUEVO);

        ResultActions resultado = mvc.perform(alta(ALTA).with(Tokens.comision()))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/socios/" + NUEVO));
        JSONAssert.assertEquals("""
                {
                  "id": "12345678-90ab-cdef-1234-567890abcdef",
                  "nombre": "Socio Nuevo",
                  "categoria": "INICIAL",
                  "estado": "ACTIVO",
                  "cuotaAlDia": true
                }
                """, json(resultado), true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSTRUCTOR", "SOCIO", "VISITANTE", "SERVICIO"})
    void altaConOtroRolQueNoEsComisionResponde403(String rol) throws Exception {
        esperar403(mvc.perform(alta(ALTA).with(Tokens.con(NUEVO, rol))), "/api/socios");
        verifyNoInteractions(servicio);
    }

    /** Cada campo obligatorio que falta da un 400 con ese campo, y solo ese. */
    static Stream<Arguments> altasSinUnCampo() {
        return Stream.of(
                Arguments.of("id", """
                        { "nombre": "Socio Nuevo", "categoria": "INICIAL", "cuotaAlDia": true }"""),
                Arguments.of("nombre", """
                        { "id": "12345678-90ab-cdef-1234-567890abcdef", "categoria": "INICIAL", "cuotaAlDia": true }"""),
                Arguments.of("categoria", """
                        { "id": "12345678-90ab-cdef-1234-567890abcdef", "nombre": "Socio Nuevo", "cuotaAlDia": true }"""),
                // Boolean y no boolean: si faltara y fuera primitivo, llegaría como false sin error
                Arguments.of("cuotaAlDia", """
                        { "id": "12345678-90ab-cdef-1234-567890abcdef", "nombre": "Socio Nuevo", "categoria": "INICIAL" }"""));
    }

    @ParameterizedTest
    @MethodSource("altasSinUnCampo")
    void altaSinUnCampoObligatorioResponde400ConEseCampo(String campo, String cuerpo) throws Exception {
        esperar400DelCampo(mvc.perform(alta(cuerpo).with(Tokens.comision())), "/api/socios", campo);
        verifyNoInteractions(servicio);
    }

    /** @NotNull + @IdSocio: un id vacío da un solo error, no dos. */
    @ParameterizedTest
    @ValueSource(strings = {"", "no-es-un-uuid", "12345678-90AB-CDEF-1234-567890ABCDEF"})
    void altaConUnIdInvalidoResponde400ConUnSoloErrorDelId(String id) throws Exception {
        String cuerpo = """
                { "id": "%s", "nombre": "Socio Nuevo", "categoria": "INICIAL", "cuotaAlDia": true }""".formatted(id);

        esperar400DelCampo(mvc.perform(alta(cuerpo).with(Tokens.comision())), "/api/socios", "id");
        verifyNoInteractions(servicio);
    }

    @Test
    void altaConNombreEnBlancoResponde400() throws Exception {
        String cuerpo = """
                { "id": "%s", "nombre": "   ", "categoria": "INICIAL", "cuotaAlDia": true }""".formatted(NUEVO);

        esperar400DelCampo(mvc.perform(alta(cuerpo).with(Tokens.comision())), "/api/socios", "nombre");
    }

    /** Valor límite del largo: 255 entra en la columna. */
    @Test
    void altaConNombreDe255CaracteresPasa() throws Exception {
        String nombre = "a".repeat(255);
        given(servicio.crear(any(SocioAltaPedido.class)))
                .willReturn(new SocioDTO(NUEVO, nombre, CategoriaSocio.INICIAL, EstadoSocio.ACTIVO, true));
        String cuerpo = """
                { "id": "%s", "nombre": "%s", "categoria": "INICIAL", "cuotaAlDia": true }""".formatted(NUEVO, nombre);

        mvc.perform(alta(cuerpo).with(Tokens.comision())).andExpect(status().isCreated());
    }

    /** 256 no entra: 400 acá, en lugar de un 500 de la base. */
    @Test
    void altaConNombreDe256CaracteresResponde400() throws Exception {
        String cuerpo = """
                { "id": "%s", "nombre": "%s", "categoria": "INICIAL", "cuotaAlDia": true }"""
                .formatted(NUEVO, "a".repeat(256));

        esperar400DelCampo(mvc.perform(alta(cuerpo).with(Tokens.comision())), "/api/socios", "nombre");
        verifyNoInteractions(servicio);
    }

    /**
     * Un enum que no existe no se puede leer: 400 con errores vacío, porque no hay un campo que nombrar (commons
     * 1.1.1, decisión 0022; contrato de socios, "el 400"). Es el comportamiento de commons, no algo de este endpoint.
     */
    @Test
    void altaConCategoriaDesconocidaResponde400ConErroresVacio() throws Exception {
        String cuerpo = """
                { "id": "%s", "nombre": "Socio Nuevo", "categoria": "EXPERTO", "cuotaAlDia": true }""".formatted(NUEVO);

        esperar400(mvc.perform(alta(cuerpo).with(Tokens.comision())), "/api/socios")
                .andExpect(jsonPath("$.errores", hasSize(0)));
        verifyNoInteractions(servicio);
    }

    @Test
    void altaDeUnSocioQueYaExisteResponde409() throws Exception {
        given(servicio.crear(any(SocioAltaPedido.class))).willThrow(new SocioDuplicadoException(NUEVO));

        esperarError(mvc.perform(alta(ALTA).with(Tokens.comision())), 409, "conflicto",
                "Conflicto con el estado actual", "SOCIO_DUPLICADO", "/api/socios");
    }

    /** El 400 va antes que el 403: el cuerpo se valida antes de mirar el rol. */
    @Test
    void altaConCuerpoInvalidoYConVisitanteResponde400YNo403() throws Exception {
        esperar400DelCampo(mvc.perform(alta("{ \"nombre\": \"Socio Nuevo\", \"categoria\": \"INICIAL\", "
                + "\"cuotaAlDia\": true }").with(Tokens.visitante())), "/api/socios", "id");
        verifyNoInteractions(servicio);
    }

    /** El 401 va antes que el 400: sin token, el cuerpo inválido ni se mira. */
    @Test
    void altaSinTokenYConCuerpoInvalidoResponde401() throws Exception {
        esperar401(mvc.perform(alta("{}")), "/api/socios");
        verifyNoInteractions(servicio);
    }

    // PUT /api/socios/{id}

    /** La baja es estado INACTIVO (A.5). */
    @Test
    void modificarConComisionResponde200() throws Exception {
        given(servicio.modificar(PLENO, new SocioModificacionPedido("Otro Nombre", EstadoSocio.INACTIVO)))
                .willReturn(new SocioDTO(PLENO, "Otro Nombre", CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true));

        esperarJson(mvc.perform(modificacion(PLENO, "{ \"nombre\": \"Otro Nombre\", \"estado\": \"INACTIVO\" }")
                .with(Tokens.comision())), """
                {
                  "id": "22222222-2222-2222-2222-222222222222",
                  "nombre": "Otro Nombre",
                  "categoria": "PLENO",
                  "estado": "INACTIVO",
                  "cuotaAlDia": true
                }
                """);
    }

    @Test
    void modificarConInstructorResponde403() throws Exception {
        esperar403(mvc.perform(modificacion(PLENO, "{ \"nombre\": \"Otro\", \"estado\": \"ACTIVO\" }")
                .with(Tokens.instructor())), "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    @Test
    void modificarSinEstadoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(modificacion(PLENO, "{ \"nombre\": \"Otro\" }").with(Tokens.comision())),
                "/api/socios/" + PLENO, "estado");
        verifyNoInteractions(servicio);
    }

    @Test
    void modificarConIdInvalidoResponde400() throws Exception {
        esperar400DelId(mvc.perform(modificacion("no-es-un-uuid", "{ \"nombre\": \"Otro\", \"estado\": \"ACTIVO\" }")
                .with(Tokens.comision())), "no-es-un-uuid");
        verifyNoInteractions(servicio);
    }

    @Test
    void modificarUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.modificar(any(), any())).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(modificacion(NO_SOCIO, "{ \"nombre\": \"Otro\", \"estado\": \"ACTIVO\" }")
                .with(Tokens.comision())), "/api/socios/" + NO_SOCIO);
    }

    @Test
    void modificarSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(modificacion(PLENO, "{ \"nombre\": \"Otro\", \"estado\": \"ACTIVO\" }")),
                "/api/socios/" + PLENO);
        verifyNoInteractions(servicio);
    }

    // PATCH /api/socios/{id}/cuota

    @Test
    void cambiarCuotaConComisionResponde200() throws Exception {
        given(servicio.cambiarCuota(PLENO, new CuotaPedido(false)))
                .willReturn(new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, false));

        mvc.perform(cuota(PLENO, "{ \"cuotaAlDia\": false }").with(Tokens.comision()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuotaAlDia").value(false));
        verify(servicio).cambiarCuota(PLENO, new CuotaPedido(false));
    }

    /** Sin el campo no llega como false: es un 400. */
    @Test
    void cambiarCuotaSinElCampoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(cuota(PLENO, "{}").with(Tokens.comision())), "/api/socios/" + PLENO + "/cuota",
                "cuotaAlDia");
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCuotaConSocioResponde403() throws Exception {
        esperar403(mvc.perform(cuota(PLENO, "{ \"cuotaAlDia\": true }").with(Tokens.socio(PLENO))),
                "/api/socios/" + PLENO + "/cuota");
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCuotaDeUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.cambiarCuota(any(), any())).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(cuota(NO_SOCIO, "{ \"cuotaAlDia\": true }").with(Tokens.comision())),
                "/api/socios/" + NO_SOCIO + "/cuota");
    }

    @Test
    void cambiarCuotaConIdInvalidoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(cuota("no-es-un-uuid", "{ \"cuotaAlDia\": true }").with(Tokens.comision())),
                "/api/socios/no-es-un-uuid/cuota", "id");
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCuotaSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(cuota(PLENO, "{ \"cuotaAlDia\": true }")), "/api/socios/" + PLENO + "/cuota");
        verifyNoInteractions(servicio);
    }

    // PATCH /api/socios/{id}/categoria

    @Test
    void cambiarCategoriaConComisionResponde200() throws Exception {
        given(servicio.cambiarCategoria(PLENO, new CategoriaPedido(CategoriaSocio.INVESTIGADOR)))
                .willReturn(new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO, true));

        mvc.perform(categoria(PLENO, "{ \"categoria\": \"INVESTIGADOR\" }").with(Tokens.comision()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria").value("INVESTIGADOR"));
    }

    @Test
    void cambiarCategoriaSinElCampoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(categoria(PLENO, "{}").with(Tokens.comision())),
                "/api/socios/" + PLENO + "/categoria", "categoria");
        verifyNoInteractions(servicio);
    }

    /** Igual que en el alta: el enum no se puede leer y errores va vacío (commons 1.1.1, decisión 0022). */
    @Test
    void cambiarCategoriaDesconocidaResponde400ConErroresVacio() throws Exception {
        esperar400(mvc.perform(categoria(PLENO, "{ \"categoria\": \"EXPERTO\" }").with(Tokens.comision())),
                "/api/socios/" + PLENO + "/categoria")
                .andExpect(jsonPath("$.errores", hasSize(0)));
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCategoriaConInstructorResponde403() throws Exception {
        esperar403(mvc.perform(categoria(PLENO, "{ \"categoria\": \"PLENO\" }").with(Tokens.instructor())),
                "/api/socios/" + PLENO + "/categoria");
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCategoriaDeUnoQueNoEsSocioResponde404() throws Exception {
        given(servicio.cambiarCategoria(any(), any())).willThrow(new SocioNoEncontradoException(NO_SOCIO));

        esperar404(mvc.perform(categoria(NO_SOCIO, "{ \"categoria\": \"PLENO\" }").with(Tokens.comision())),
                "/api/socios/" + NO_SOCIO + "/categoria");
    }

    @Test
    void cambiarCategoriaConIdInvalidoResponde400() throws Exception {
        esperar400DelCampo(mvc.perform(categoria("no-es-un-uuid", "{ \"categoria\": \"PLENO\" }").with(Tokens.comision())),
                "/api/socios/no-es-un-uuid/categoria", "id");
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiarCategoriaSinTokenResponde401() throws Exception {
        esperar401(mvc.perform(categoria(PLENO, "{ \"categoria\": \"PLENO\" }")),
                "/api/socios/" + PLENO + "/categoria");
        verifyNoInteractions(servicio);
    }
}

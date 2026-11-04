package ar.edu.utn.frc.club.socios.inasistencia;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.config.SeguridadConfig;
import ar.edu.utn.frc.club.socios.inasistencia.InasistenciaService.Resultado;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaPedido;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaRespuestaDTO;

/**
 * Test de proveedor (contrato de socios, "Cómo se verifica"): POST /internal/socios/{sub}/inasistencias con el
 * servicio simulado. Cada test nombra el ejemplo del contrato que usa. Las respuestas 201 y 200 se comparan enteras;
 * en los errores, solo las partes que son contrato (status, type, title, codigo, instance y los campo de errores).
 * El manejador de errores de commons llega solo, sin importarlo (decisión 0004, punto 3).
 */
@WebMvcTest(InasistenciaInternoController.class)
@Import(SeguridadConfig.class)
class InasistenciaInternoControllerTest {

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    /** inasistencia-pedido, el cuerpo de A.3. */
    private static final String PEDIDO = """
            { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
            """;
    private static final InasistenciaPedido PEDIDO_42 =
            new InasistenciaPedido(42L, Instant.parse("2026-11-15T02:00:00Z"), MotivoInasistencia.NO_ASISTIO);

    private static final String UNA = """
            { "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
            """;
    private static final String TRES_SUSPENDIDO = """
            { "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
            """;
    private static final Instant FIN_DE_LA_SUSPENSION = Instant.parse("2026-12-15T02:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InasistenciaService servicio;

    private static MockHttpServletRequestBuilder inasistencias(String sub, String cuerpo) {
        return post("/internal/socios/{sub}/inasistencias", sub).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private static Resultado nueva(int cuenta, Instant suspendidoHasta) {
        return new Resultado(InasistenciaRespuestaDTO.de(cuenta, suspendidoHasta), true);
    }

    private static Resultado repetida(int cuenta, Instant suspendidoHasta) {
        return new Resultado(InasistenciaRespuestaDTO.de(cuenta, suspendidoHasta), false);
    }

    /** Las partes del ProblemDetail que son contrato. */
    private ResultActions esperarError(ResultActions resultado, int estado, String tipo, String titulo, String codigo,
                                       String sub) throws Exception {
        return resultado.andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/" + tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.instance").value("/internal/socios/" + sub + "/inasistencias"));
    }

    private ResultActions esperar400(ResultActions resultado, String sub) throws Exception {
        return esperarError(resultado, 400, "validacion", "Datos de entrada inválidos", "VALIDACION", sub);
    }

    private void esperar403(ResultActions resultado, String sub) throws Exception {
        esperarError(resultado, 403, "prohibido", "Acceso prohibido", "PROHIBIDO", sub);
    }

    // Ejemplos del contrato (201 y 200)

    /** Nombre del ejemplo, sub de la ruta, cuerpo, pedido que tiene que llegar al servicio, resultado y respuesta. */
    static Stream<Arguments> ejemplos() {
        return Stream.of(
                Arguments.of("inasistencia-primera", PLENO, PEDIDO, PEDIDO_42, nueva(1, null), 201, UNA),
                Arguments.of("inasistencia-repetida", PLENO, PEDIDO, PEDIDO_42, repetida(1, null), 200, UNA),
                Arguments.of("inasistencia-misma-reserva-otro-socio", INICIAL, PEDIDO, PEDIDO_42, repetida(1, null),
                        200, UNA),
                Arguments.of("inasistencia-tercera", PLENO, PEDIDO, PEDIDO_42, nueva(3, FIN_DE_LA_SUSPENSION), 201,
                        TRES_SUSPENDIDO),
                Arguments.of("inasistencia-tercera-repetida", PLENO, PEDIDO, PEDIDO_42,
                        repetida(3, FIN_DE_LA_SUSPENSION), 200, TRES_SUSPENDIDO),
                Arguments.of("inasistencia-tercera-cancelacion-tardia", PLENO, """
                                { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "CANCELACION_TARDIA" }
                                """,
                        new InasistenciaPedido(42L, Instant.parse("2026-11-15T02:00:00Z"),
                                MotivoInasistencia.CANCELACION_TARDIA),
                        nueva(3, FIN_DE_LA_SUSPENSION), 201, TRES_SUSPENDIDO),
                Arguments.of("inasistencia-tercera-desordenada", PLENO, PEDIDO, PEDIDO_42,
                        nueva(3, FIN_DE_LA_SUSPENSION), 201, TRES_SUSPENDIDO),
                Arguments.of("inasistencia-cuarta", PLENO, """
                                { "reservaId": 43, "fecha": "2026-11-22T02:00:00Z", "motivo": "NO_ASISTIO" }
                                """,
                        new InasistenciaPedido(43L, Instant.parse("2026-11-22T02:00:00Z"), MotivoInasistencia.NO_ASISTIO),
                        nueva(1, FIN_DE_LA_SUSPENSION), 201, """
                                { "inasistenciasEnVentana": 1, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
                                """),
                Arguments.of("inasistencia-ventana-dia-90", PLENO, PEDIDO, PEDIDO_42, nueva(3, FIN_DE_LA_SUSPENSION),
                        201, TRES_SUSPENDIDO),
                Arguments.of("inasistencia-ventana-dia-91", PLENO, PEDIDO, PEDIDO_42, nueva(2, null), 201, """
                        { "inasistenciasEnVentana": 2, "suspendido": false, "suspendidoHasta": null }
                        """),
                Arguments.of("inasistencia-mas-del-limite", INVESTIGADOR, """
                                { "reservaId": 53, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
                                """,
                        new InasistenciaPedido(53L, Instant.parse("2026-11-15T02:00:00Z"), MotivoInasistencia.NO_ASISTIO),
                        nueva(4, FIN_DE_LA_SUSPENSION), 201, """
                                { "inasistenciasEnVentana": 4, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
                                """),
                Arguments.of("inasistencia-registro-tardio", PLENO, """
                                { "reservaId": 62, "fecha": "2026-08-01T02:00:00Z", "motivo": "NO_ASISTIO" }
                                """,
                        new InasistenciaPedido(62L, Instant.parse("2026-08-01T02:00:00Z"), MotivoInasistencia.NO_ASISTIO),
                        nueva(1, null), 201, UNA));
    }

    /**
     * El servicio recibe el sub de la ruta y el pedido convertido (fecha como Instant, motivo como enum), y la
     * respuesta sale entera, con suspendidoHasta en ISO-8601 con Z o null. El 201 no lleva Location.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("ejemplos")
    void ejemploDelContrato(String nombre, String sub, String cuerpo, InasistenciaPedido pedido, Resultado resultado,
                            int estado, String respuesta) throws Exception {
        given(servicio.registrar(sub, pedido)).willReturn(resultado);

        String recibido = mvc.perform(inasistencias(sub, cuerpo).with(Tokens.servicio()))
                .andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JSONAssert.assertEquals(respuesta, recibido, true);
        verify(servicio).registrar(sub, pedido);
    }

    // Errores, en el orden del contrato: 401 → 400 → 403 → 404

    /** error-sin-token. */
    @Test
    void sinTokenResponde401() throws Exception {
        esperarError(mvc.perform(inasistencias(PLENO, PEDIDO)), 401, "no-autenticado", "No autenticado",
                "NO_AUTENTICADO", PLENO)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        verifyNoInteractions(servicio);
    }

    /** El 401 va antes que el 400: sin token, el cuerpo inválido ni se mira. */
    @Test
    void sinTokenYConCuerpoInvalidoResponde401() throws Exception {
        esperarError(mvc.perform(inasistencias(PLENO, "{ \"reservaId\": 0 }")), 401, "no-autenticado",
                "No autenticado", "NO_AUTENTICADO", PLENO);
        verifyNoInteractions(servicio);
    }

    /** error-inasistencia-cuerpo-invalido: falta el motivo. Falla la validación de un campo, así que lleva errores. */
    @Test
    void errorInasistenciaCuerpoInvalido() throws Exception {
        esperar400(mvc.perform(inasistencias(PLENO, """
                { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z" }
                """).with(Tokens.servicio())), PLENO)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("motivo"));
        verifyNoInteractions(servicio);
    }

    /** error-inasistencia-reserva-invalida: reservaId tiene que ser positivo. */
    @Test
    void errorInasistenciaReservaInvalida() throws Exception {
        esperar400(mvc.perform(inasistencias(PLENO, """
                { "reservaId": 0, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
                """).with(Tokens.servicio())), PLENO)
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("reservaId"));
        verifyNoInteractions(servicio);
    }

    /**
     * error-inasistencia-motivo-desconocido: el cuerpo no se puede leer, así que errores va vacío: no hay un campo que
     * nombrar (commons 1.1.1, decisión 0022 de B).
     */
    @Test
    void errorInasistenciaMotivoDesconocido() throws Exception {
        esperar400(mvc.perform(inasistencias(PLENO, """
                { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "OTRO" }
                """).with(Tokens.servicio())), PLENO)
                .andExpect(jsonPath("$.errores", hasSize(0)));
        verifyNoInteractions(servicio);
    }

    /** Contrato, aclaración del 400: una fecha con formato inválido tampoco se puede leer, y errores va vacío. */
    @Test
    void unaFechaConFormatoInvalidoResponde400ConErroresVacio() throws Exception {
        esperar400(mvc.perform(inasistencias(PLENO, """
                { "reservaId": 42, "fecha": "ayer", "motivo": "NO_ASISTIO" }
                """).with(Tokens.servicio())), PLENO)
                .andExpect(jsonPath("$.errores", hasSize(0)));
        verifyNoInteractions(servicio);
    }

    /** El 400 va antes que el 403: con un token de solo VISITANTE, que daría 403, un cuerpo inválido da 400. */
    @Test
    void cuerpoInvalidoConSoloVisitanteResponde400AntesQueElRol() throws Exception {
        esperar400(mvc.perform(inasistencias(PLENO, """
                { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z" }
                """).with(Tokens.visitante())), PLENO);
        verifyNoInteractions(servicio);
    }

    /** error-inasistencia-sin-servicio: socio.pleno, aunque el sub sea el suyo. El cuerpo es válido: solo falla el rol. */
    @Test
    void errorInasistenciaSinServicio() throws Exception {
        esperar403(mvc.perform(inasistencias(PLENO, PEDIDO).with(Tokens.socio(PLENO))), PLENO);
        verifyNoInteractions(servicio);
    }

    /** Plan 2.2: ningún rol de persona registra inasistencias. El cuerpo es válido: solo falla el rol. */
    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "VISITANTE" })
    void conOtroRolQueNoEsServicioResponde403(String rol) throws Exception {
        JwtRequestPostProcessor token = Tokens.con("sub-de-" + rol.toLowerCase(), rol);

        esperar403(mvc.perform(inasistencias(PLENO, PEDIDO).with(token)), PLENO);
        verifyNoInteractions(servicio);
    }

    /** error-inasistencia-no-socio: con el token de servicio, el sub que no es socio da 404. */
    @Test
    void errorInasistenciaNoSocio() throws Exception {
        given(servicio.registrar(NO_SOCIO, PEDIDO_42)).willThrow(
                new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe el socio " + NO_SOCIO));

        esperarError(mvc.perform(inasistencias(NO_SOCIO, PEDIDO).with(Tokens.servicio())),
                404, "no-encontrado", "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", NO_SOCIO);
    }
}

package ar.edu.utn.frc.club.socios.elegibilidad;

import static org.hamcrest.Matchers.hasSize;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.config.SeguridadConfig;
import ar.edu.utn.frc.club.socios.elegibilidad.dto.ElegibilidadDTO;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;

/**
 * Test de proveedor (contrato de socios, "Cómo se verifica"): GET /internal/socios/{sub}/elegibilidad con el
 * servicio simulado. Cada test nombra el ejemplo del contrato que usa. Los 200 se comparan enteros; en los errores,
 * solo las partes que son contrato (status, type, title, codigo, instance): el detail es texto para personas.
 */
@WebMvcTest(ElegibilidadInternoController.class)
@Import(SeguridadConfig.class)
class ElegibilidadInternoControllerTest {

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = Tokens.SOCIO_PLENO;
    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String SUSPENDIDO = "55555555-5555-5555-5555-555555555555";
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = Tokens.INSTRUCTOR;

    private static final ElegibilidadDTO DTO_PLENO =
            new ElegibilidadDTO(PLENO, true, true, null, true, CategoriaSocio.PLENO, 2);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ElegibilidadService servicio;

    private static MockHttpServletRequestBuilder elegibilidad(String sub) {
        return get("/internal/socios/{sub}/elegibilidad", sub);
    }

    private void esperarJson(ResultActions resultado, String esperado) throws Exception {
        String cuerpo = resultado.andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals(esperado, cuerpo, true);
    }

    /** Las partes del ProblemDetail que son contrato. instance es la ruta, sin la query. */
    private ResultActions esperarError(ResultActions resultado, int estado, String tipo, String titulo, String codigo,
                                       String sub) throws Exception {
        return resultado.andExpect(status().is(estado))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(estado))
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/" + tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.instance").value("/internal/socios/" + sub + "/elegibilidad"));
    }

    private void esperar403(ResultActions resultado, String sub) throws Exception {
        esperarError(resultado, 403, "prohibido", "Acceso prohibido", "PROHIBIDO", sub);
    }

    // Ejemplos del contrato (200)

    @Test
    void elegibilidadPleno() throws Exception {
        given(servicio.consultar(PLENO, null)).willReturn(DTO_PLENO);

        esperarJson(mvc.perform(elegibilidad(PLENO).with(Tokens.socio(PLENO))), """
                {
                  "socioId": "22222222-2222-2222-2222-222222222222",
                  "activo": true,
                  "cuotaAlDia": true,
                  "suspendidoHasta": null,
                  "habilitado": true,
                  "categoria": "PLENO",
                  "cupoSemanal": 2
                }
                """);
    }

    @Test
    void elegibilidadPlenoAvanzada() throws Exception {
        given(servicio.consultar(PLENO, TipoHabilitacion.AVANZADA))
                .willReturn(new ElegibilidadDTO(PLENO, true, true, null, false, CategoriaSocio.PLENO, 2));

        esperarJson(mvc.perform(elegibilidad(PLENO).param("habilitacion", "AVANZADA").with(Tokens.socio(PLENO))), """
                {
                  "socioId": "22222222-2222-2222-2222-222222222222",
                  "activo": true,
                  "cuotaAlDia": true,
                  "suspendidoHasta": null,
                  "habilitado": false,
                  "categoria": "PLENO",
                  "cupoSemanal": 2
                }
                """);
    }

    @Test
    void elegibilidadInvestigadorAvanzada() throws Exception {
        given(servicio.consultar(INVESTIGADOR, TipoHabilitacion.AVANZADA))
                .willReturn(new ElegibilidadDTO(INVESTIGADOR, true, true, null, true, CategoriaSocio.INVESTIGADOR, 4));

        esperarJson(mvc.perform(elegibilidad(INVESTIGADOR).param("habilitacion", "AVANZADA").with(Tokens.servicio())), """
                {
                  "socioId": "33333333-3333-3333-3333-333333333333",
                  "activo": true,
                  "cuotaAlDia": true,
                  "suspendidoHasta": null,
                  "habilitado": true,
                  "categoria": "INVESTIGADOR",
                  "cupoSemanal": 4
                }
                """);
    }

    @Test
    void elegibilidadInicialBasica() throws Exception {
        given(servicio.consultar(INICIAL, TipoHabilitacion.BASICA))
                .willReturn(new ElegibilidadDTO(INICIAL, true, true, null, true, CategoriaSocio.INICIAL, 1));

        esperarJson(mvc.perform(elegibilidad(INICIAL).param("habilitacion", "BASICA").with(Tokens.servicio())), """
                {
                  "socioId": "11111111-1111-1111-1111-111111111111",
                  "activo": true,
                  "cuotaAlDia": true,
                  "suspendidoHasta": null,
                  "habilitado": true,
                  "categoria": "INICIAL",
                  "cupoSemanal": 1
                }
                """);
    }

    @Test
    void elegibilidadMoroso() throws Exception {
        given(servicio.consultar(MOROSO, null))
                .willReturn(new ElegibilidadDTO(MOROSO, true, false, null, true, CategoriaSocio.PLENO, 2));

        esperarJson(mvc.perform(elegibilidad(MOROSO).with(Tokens.servicio())), """
                {
                  "socioId": "44444444-4444-4444-4444-444444444444",
                  "activo": true,
                  "cuotaAlDia": false,
                  "suspendidoHasta": null,
                  "habilitado": true,
                  "categoria": "PLENO",
                  "cupoSemanal": 2
                }
                """);
    }

    /** El Instant sale en ISO-8601 con Z, no como número. */
    @Test
    void elegibilidadSuspendido() throws Exception {
        given(servicio.consultar(SUSPENDIDO, null)).willReturn(new ElegibilidadDTO(SUSPENDIDO, true, true,
                Instant.parse("2026-12-01T12:00:00Z"), true, CategoriaSocio.PLENO, 2));

        esperarJson(mvc.perform(elegibilidad(SUSPENDIDO).with(Tokens.servicio())), """
                {
                  "socioId": "55555555-5555-5555-5555-555555555555",
                  "activo": true,
                  "cuotaAlDia": true,
                  "suspendidoHasta": "2026-12-01T12:00:00Z",
                  "habilitado": true,
                  "categoria": "PLENO",
                  "cupoSemanal": 2
                }
                """);
    }

    @Test
    void elegibilidadInactivo() throws Exception {
        given(servicio.consultar(INACTIVO, null))
                .willReturn(new ElegibilidadDTO(INACTIVO, false, true, null, true, CategoriaSocio.PLENO, 2));

        esperarJson(mvc.perform(elegibilidad(INACTIVO).with(Tokens.servicio())), """
                {
                  "socioId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                  "activo": false,
                  "cuotaAlDia": true,
                  "suspendidoHasta": null,
                  "habilitado": true,
                  "categoria": "PLENO",
                  "cupoSemanal": 2
                }
                """);
    }

    /** A.3: además de SOCIO con su sub, autorizan SERVICIO, INSTRUCTOR y COMISION, para cualquier sub. */
    @Test
    void servicioInstructorYComisionPuedenConsultarCualquierSocio() throws Exception {
        given(servicio.consultar(PLENO, null)).willReturn(DTO_PLENO);

        for (JwtRequestPostProcessor token : List.of(Tokens.servicio(), Tokens.instructor(), Tokens.comision())) {
            mvc.perform(elegibilidad(PLENO).with(token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.socioId").value(PLENO));
        }
    }

    // Errores, en el orden del contrato: 401 → 400 → 403 → 404

    /** error-sin-token. */
    @Test
    void sinTokenResponde401() throws Exception {
        esperarError(mvc.perform(elegibilidad(PLENO)), 401, "no-autenticado", "No autenticado", "NO_AUTENTICADO", PLENO)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        verifyNoInteractions(servicio);
    }

    /** El 401 va antes que el 400: sin token, el parámetro inválido ni se mira. */
    @Test
    void sinTokenYConHabilitacionInvalidaResponde401() throws Exception {
        esperarError(mvc.perform(elegibilidad(PLENO).param("habilitacion", "EXPERTA")),
                401, "no-autenticado", "No autenticado", "NO_AUTENTICADO", PLENO);
    }

    /**
     * error-elegibilidad-habilitacion-invalida: con un token de solo VISITANTE, que daría 403, sale 400; el 400 va
     * antes que el rol. El valor no se puede convertir a TipoHabilitacion: es un parámetro de tipo incorrecto, y
     * errores lo nombra (commons 1.1.1, decisión 0022 de B). Se compara solo el campo: el mensaje es texto para personas.
     */
    @Test
    void habilitacionInvalidaResponde400AntesQueElRol() throws Exception {
        esperarError(mvc.perform(elegibilidad(PLENO).param("habilitacion", "EXPERTA").with(Tokens.visitante())),
                400, "validacion", "Datos de entrada inválidos", "VALIDACION", PLENO)
                .andExpect(jsonPath("$.errores", hasSize(1)))
                .andExpect(jsonPath("$.errores[0].campo").value("habilitacion"));
        verifyNoInteractions(servicio);
    }

    /** error-elegibilidad-rol-visitante. */
    @Test
    void conSoloVisitanteResponde403() throws Exception {
        esperar403(mvc.perform(elegibilidad(PLENO).with(Tokens.visitante())), PLENO);
        verifyNoInteractions(servicio);
    }

    /** error-elegibilidad-socio-ajeno: socio.pleno pide la de socio.inicial. No se consulta la base. */
    @Test
    void unSocioQuePideOtroSubResponde403() throws Exception {
        esperar403(mvc.perform(elegibilidad(INICIAL).with(Tokens.socio(PLENO))), INICIAL);
        verifyNoInteractions(servicio);
    }

    /** error-elegibilidad-socio-ajeno-inexistente: 403 y no 404, para no revelar qué sub existen. */
    @Test
    void unSocioQuePideUnSubQueNoEsSocioResponde403YNo404() throws Exception {
        esperar403(mvc.perform(elegibilidad(NO_SOCIO).with(Tokens.socio(PLENO))), NO_SOCIO);
        verifyNoInteractions(servicio);
    }

    /** error-elegibilidad-no-socio: con un rol que alcanza, el sub que no es socio da 404. */
    @Test
    void unSubQueNoEsSocioResponde404() throws Exception {
        given(servicio.consultar(NO_SOCIO, null)).willThrow(
                new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe el socio " + NO_SOCIO));

        esperarError(mvc.perform(elegibilidad(NO_SOCIO).with(Tokens.servicio())),
                404, "no-encontrado", "Recurso no encontrado", "SOCIO_NO_ENCONTRADO", NO_SOCIO);
    }
}

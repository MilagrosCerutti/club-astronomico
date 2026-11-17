package ar.edu.utn.frc.club.observaciones.cierre;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.cierre.dto.CierrePedido;
import ar.edu.utn.frc.club.observaciones.cierre.dto.DanioPedido;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SocioNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * Ruta, roles, validación y formato de los errores (Anexo A.4 y A.5), con el servicio simulado. El 401 se verifica con
 * el estado y el codigo NO_AUTENTICADO: lo arman las respuestas de commons en SeguridadConfig (decisión 0011, punto 5).
 */
@WebMvcTest(CierreController.class)
@Import(SeguridadConfig.class)
class CierreControllerTest {

    private static final String RUTA = "/api/reservas/42/cierre";
    private static final String SUB = CierreDePrueba.SOCIO_PLENO;
    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant FIN = Instant.parse("2026-11-15T04:00:00Z");

    /** El pedido de A.5. */
    private static final String PEDIDO = """
            { "asistio": true, "horasUso": 2.0, "danio": { "descripcion": "El enfocador quedó trabado" } }
            """;
    private static final CierrePedido PEDIDO_LEIDO =
            new CierrePedido(true, 2.0, new DanioPedido("El enfocador quedó trabado"));
    private static final String SIN_HORAS = "{ \"asistio\": true }";

    private static final ReservaDTO CERRADA = new ReservaDTO(42L, SUB, CategoriaSocio.PLENO, 3L, 6L, 1L, INICIO, FIN,
            EstadoReserva.FINALIZADA, List.of(), null, false, true, 2.0, null, null, INICIO);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CierreSesionService servicio;

    /** roles separados por coma, por ejemplo "SOCIO,INSTRUCTOR". */
    private static JwtRequestPostProcessor conRoles(String roles) {
        return jwt().jwt(j -> j.subject(SUB))
                .authorities(AuthorityUtils.commaSeparatedStringToAuthorityList("ROLE_" + roles.replace(",", ",ROLE_")));
    }

    private ResultActions cerrar(String roles, String cuerpo) throws Exception {
        return mvc.perform(post(RUTA).with(conRoles(roles)).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions cerrarComoSocio(String cuerpo) throws Exception {
        return cerrar("SOCIO", cuerpo);
    }

    private void elServicioLanza(RuntimeException error) {
        when(servicio.cerrar(any(), any(), anyBoolean(), any())).thenThrow(error);
    }

    // --- Éxito -----------------------------------------------------------------------------------

    /** Decisión 0015, punto 9: 200 con el ReservaDTO de A.5. */
    @Test
    void responde200ConLaReservaCerrada() throws Exception {
        when(servicio.cerrar(42L, SUB, false, PEDIDO_LEIDO)).thenReturn(CERRADA);

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.asistio").value(true))
                .andExpect(jsonPath("$.horasUso").value(2.0))
                .andExpect(jsonPath("$.cierreAutomatico").value(false));
    }

    /** Punto 12: con INSTRUCTOR cierra como instructor, aunque también tenga SOCIO. VISITANTE no cambia nada. */
    @ParameterizedTest
    @CsvSource({ "SOCIO,false", "'SOCIO,VISITANTE',false", "INSTRUCTOR,true", "'SOCIO,INSTRUCTOR',true" })
    void elServicioRecibeElSubDelTokenYSiEsInstructor(String roles, boolean esInstructor) throws Exception {
        when(servicio.cerrar(any(), any(), anyBoolean(), any())).thenReturn(CERRADA);

        cerrar(roles, PEDIDO).andExpect(status().isOk());

        verify(servicio).cerrar(42L, SUB, esInstructor, PEDIDO_LEIDO);
    }

    /** reportadoPor es siempre el sub del token: si el cuerpo lo trae, no llega a ningún lado. */
    @Test
    void unReportadoPorEnElCuerpoSeIgnora() throws Exception {
        when(servicio.cerrar(any(), any(), anyBoolean(), any())).thenReturn(CERRADA);

        cerrarComoSocio("""
                { "asistio": true, "horasUso": 2.0,
                  "danio": { "descripcion": "El enfocador quedó trabado", "reportadoPor": "otra-persona" } }
                """).andExpect(status().isOk());

        verify(servicio).cerrar(42L, SUB, false, PEDIDO_LEIDO);
    }

    /** A.5: si no asistió, las horas se ignoran, aunque vengan inválidas. */
    @Test
    void siNoAsistioLasHorasInvalidasNoSonUn400() throws Exception {
        when(servicio.cerrar(any(), any(), anyBoolean(), any())).thenReturn(CERRADA);

        cerrar("INSTRUCTOR", "{ \"asistio\": false, \"horasUso\": -3 }").andExpect(status().isOk());
    }

    // --- Rol y token -----------------------------------------------------------------------------

    /** Dominio §9. */
    @ParameterizedTest
    @ValueSource(strings = { "COMISION", "VISITANTE" })
    void conOtroRolEs403(String rol) throws Exception {
        cerrar(rol, PEDIDO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(RUTA));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** Spring valida el cuerpo antes de invocar el método, y @PreAuthorize actúa al invocarlo (decisión 0015, punto 5). */
    @Test
    void elCuerpoInvalidoSeControlaAntesQueElRol() throws Exception {
        cerrar("COMISION", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    // --- 400 -------------------------------------------------------------------------------------

    private static final String HORAS_OBLIGATORIAS = "Si el socio asistió, las horas de uso son obligatorias y mayores que 0";
    private static final String DESCRIPCION_OBLIGATORIA = "La descripción del daño es obligatoria";
    private static final String DESCRIPCION_LARGA = "La descripción del daño admite hasta 1000 caracteres";

    private void es400SobreElCampo(String cuerpo, String campo, String mensaje) throws Exception {
        cerrarComoSocio(cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value(RUTA))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value(campo))
                .andExpect(jsonPath("$.errores[0].mensaje").value(mensaje));
        verifyNoInteractions(servicio);
    }

    /** Un cuerpo sin asistio no es false: para un socio, false sería un 403 sin sentido. */
    @Test
    void sinAsistenciaEs400() throws Exception {
        es400SobreElCampo("{ \"horasUso\": 2.0 }", "asistio", "La asistencia es obligatoria");
    }

    @Test
    void siAsistioSinHorasEs400() throws Exception {
        es400SobreElCampo(SIN_HORAS, "horasUsoValidas", HORAS_OBLIGATORIAS);
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1.5" })
    void siAsistioConHorasNoPositivasEs400(String horas) throws Exception {
        es400SobreElCampo("{ \"asistio\": true, \"horasUso\": " + horas + " }", "horasUsoValidas", HORAS_OBLIGATORIAS);
    }

    @Test
    void unDanioSinDescripcionEs400() throws Exception {
        es400SobreElCampo("{ \"asistio\": true, \"horasUso\": 2.0, \"danio\": { } }", "danio.descripcion", DESCRIPCION_OBLIGATORIA);
    }

    @Test
    void unaDescripcionDeMasDe1000CaracteresEs400() throws Exception {
        es400SobreElCampo("{ \"asistio\": true, \"horasUso\": 2.0, \"danio\": { \"descripcion\": \""
                + "x".repeat(1001) + "\" } }", "danio.descripcion", DESCRIPCION_LARGA);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{ \"asistio\": ", "", "{ \"asistio\": \"tal vez\" }" })
    void unCuerpoQueNoSePuedeLeerEs400(String cuerpo) throws Exception {
        cerrarComoSocio(cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    @Test
    void unIdQueNoEsUnNumeroEs400() throws Exception {
        mvc.perform(post("/api/reservas/abc/cierre").with(conRoles("SOCIO"))
                        .contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0015, punto 8: el tope lo controla el servicio, y el 400 tiene el mismo formato que los demás. */
    @Test
    void elTopeDeHorasEs400SobreHorasUsoConLosErroresPorCampo() throws Exception {
        elServicioLanza(new HorasUsoInvalidasException("Las horas de uso no pueden superar la duración del turno (2.0 h)"));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/validacion"))
                .andExpect(jsonPath("$.title").value("Datos de entrada inválidos"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value(RUTA))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("horasUso"))
                .andExpect(jsonPath("$.errores[0].mensaje")
                        .value("Las horas de uso no pueden superar la duración del turno (2.0 h)"));
    }

    // --- Errores del servicio: el ProblemDetail de A.4 ---------------------------------------------

    @Test
    void unaReservaAjenaEs403() throws Exception {
        elServicioLanza(new ProhibidoException("Solo podés cerrar tus propias reservas"));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    @Test
    void unaReservaQueNoExisteEs404() throws Exception {
        elServicioLanza(new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA", "No existe la reserva 42"));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RESERVA_NO_ENCONTRADA"));
    }

    /** Decisión 0015, punto 7: 404, sin traducir a 422 R1. */
    @Test
    void elSocioNoEncontradoEs404SinTraducir() throws Exception {
        elServicioLanza(new SocioNoEncontradoException(SUB));

        cerrar("INSTRUCTOR", "{ \"asistio\": false }")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.regla").doesNotExist());
    }

    @Test
    void unEstadoQueNoSeCierraEs409() throws Exception {
        elServicioLanza(new ConflictoException("TRANSICION_INVALIDA", "No se puede finalizar una reserva CANCELADA"));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }

    @Test
    void fueraDeLaVentanaEs422ConLaRegla() throws Exception {
        elServicioLanza(new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO", "Fuera de plazo"));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R15_FUERA_DE_PLAZO"))
                .andExpect(jsonPath("$.regla").value("R15"));
    }

    @Test
    void siOtroServicioNoRespondeEs503() throws Exception {
        elServicioLanza(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));

        cerrarComoSocio(PEDIDO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));
    }
}

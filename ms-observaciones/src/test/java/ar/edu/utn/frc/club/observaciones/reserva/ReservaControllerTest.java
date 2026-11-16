package ar.edu.utn.frc.club.observaciones.reserva;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Rutas, roles, validación y formato de los errores (Anexo A.4 y A.5), con el servicio simulado. El 401 lo responde
 * RespuestasSeguridad de commons desde el filtro (decisión 0011): acá se verifica su codigo; el cuerpo completo lo
 * verifica PingControllerTest. El 403 por rol lo responde el manejador global de commons, porque @PreAuthorize falla
 * dentro del controller (decisión 0011, punto 6).
 */
@WebMvcTest(ReservaController.class)
@Import(SeguridadConfig.class)
class ReservaControllerTest {

    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant FIN = Instant.parse("2026-11-15T04:00:00Z");
    private static final Instant CREADA_EN = Instant.parse("2026-10-22T21:15:00Z");

    /** El pedido de A.5. */
    private static final String PEDIDO = """
            { "equipoId": 3, "objetoId": 6, "sitioId": 1, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
            """;
    private static final ReservaPedido PEDIDO_LEIDO = new ReservaPedido(3L, 6L, 1L, INICIO, FIN);

    /** La respuesta de A.5, con todos sus campos. */
    private static final ReservaDTO RESERVA = new ReservaDTO(42L, SOCIO, CategoriaSocio.PLENO, 3L, 6L, 1L, INICIO, FIN,
            EstadoReserva.CONFIRMADA, List.of(Advertencia.RIESGO_ROCIO), null, false, null, null,
            new UltimaEvaluacion(Veredicto.FACTIBLE, null, null, null, CREADA_EN),
            new Aviso("Tu reserva quedó confirmada", CREADA_EN), CREADA_EN);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReservaService servicio;

    private static JwtRequestPostProcessor conRol(String rol) {
        return jwt().jwt(j -> j.subject(SOCIO)).authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    /** roles separados por coma, por ejemplo "SOCIO,INSTRUCTOR". */
    private static JwtRequestPostProcessor conRoles(String roles) {
        return jwt().jwt(j -> j.subject(SOCIO))
                .authorities(AuthorityUtils.commaSeparatedStringToAuthorityList("ROLE_" + roles.replace(",", ",ROLE_")));
    }

    private static JwtRequestPostProcessor socio() {
        return conRol("SOCIO");
    }

    private ResultActions crear(String cuerpo) throws Exception {
        return mvc.perform(post("/api/reservas").with(socio()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions modificar(String cuerpo) throws Exception {
        return mvc.perform(put("/api/reservas/42").with(socio()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** El pedido de A.5 con el inicio a las 02:00 y el fin que se pasa. */
    private static String pedidoConFin(String fin) {
        return """
                { "equipoId": 3, "objetoId": 6, "sitioId": 1, "inicio": "2026-11-15T02:00:00Z", "fin": "%s" }
                """.formatted(fin);
    }

    /** Un {id} que no es un número: commons nombra el parámetro de la ruta (decisión 0022, punto 4). */
    private static void esperar400DelId(ResultActions respuesta) throws Exception {
        respuesta
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("No tiene el tipo esperado"));
    }

    // --- POST: éxito -----------------------------------------------------------------------------

    @Test
    void crearResponde201ConLocationYElJsonDeA5() throws Exception {
        when(servicio.crear(SOCIO, PEDIDO_LEIDO)).thenReturn(RESERVA);

        crear(PEDIDO)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/reservas/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.socioId").value(SOCIO))
                .andExpect(jsonPath("$.categoriaSocio").value("PLENO"))
                .andExpect(jsonPath("$.equipoId").value(3))
                .andExpect(jsonPath("$.objetoId").value(6))
                .andExpect(jsonPath("$.sitioId").value(1))
                .andExpect(jsonPath("$.inicio").value("2026-11-15T02:00:00Z"))
                .andExpect(jsonPath("$.fin").value("2026-11-15T04:00:00Z"))
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"))
                .andExpect(jsonPath("$.advertencias[0]").value("RIESGO_ROCIO"))
                .andExpect(jsonPath("$.motivoCancelacion").isEmpty())
                .andExpect(jsonPath("$.cierreAutomatico").value(false))
                .andExpect(jsonPath("$.asistio").isEmpty())
                .andExpect(jsonPath("$.horasUso").isEmpty())
                .andExpect(jsonPath("$.ultimaEvaluacion.veredicto").value("FACTIBLE"))
                .andExpect(jsonPath("$.ultimaEvaluacion.regla").isEmpty())
                .andExpect(jsonPath("$.ultimaEvaluacion.codigo").isEmpty())
                .andExpect(jsonPath("$.ultimaEvaluacion.motivo").isEmpty())
                .andExpect(jsonPath("$.ultimaEvaluacion.evaluadoEn").value("2026-10-22T21:15:00Z"))
                .andExpect(jsonPath("$.ultimoAviso.mensaje").value("Tu reserva quedó confirmada"))
                .andExpect(jsonPath("$.ultimoAviso.fecha").value("2026-10-22T21:15:00Z"))
                .andExpect(jsonPath("$.creadaEn").value("2026-10-22T21:15:00Z"));
    }

    /** Proceso A, paso 1: el socio es el sub del token. Un socioId en el cuerpo no llega a ningún lado. */
    @Test
    void elSocioEsElDelTokenAunqueElCuerpoTraigaOtro() throws Exception {
        when(servicio.crear(any(), any())).thenReturn(RESERVA);

        crear("""
                { "socioId": "33333333-3333-3333-3333-333333333333", "equipoId": 3, "objetoId": 6, "sitioId": 1,
                  "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
                """).andExpect(status().isCreated());

        verify(servicio).crear(SOCIO, PEDIDO_LEIDO);
    }

    @Test
    void elSitioEsOpcional() throws Exception {
        when(servicio.crear(any(), any())).thenReturn(RESERVA);

        crear("""
                { "equipoId": 3, "objetoId": 6, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
                """).andExpect(status().isCreated());

        verify(servicio).crear(SOCIO, new ReservaPedido(3L, 6L, null, INICIO, FIN));
    }

    // --- POST: rol y token -----------------------------------------------------------------------

    /** Dominio §9: reservar es solo del rol SOCIO. */
    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "VISITANTE" })
    void conOtroRolCrearEs403(String rol) throws Exception {
        mvc.perform(post("/api/reservas").with(conRol(rol)).contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value("/api/reservas"));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenCrearEs401() throws Exception {
        mvc.perform(post("/api/reservas").contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** Spring valida el cuerpo al armar los argumentos, antes del método donde actúa @PreAuthorize. */
    @Test
    void elCuerpoInvalidoSeControlaAntesQueElRol() throws Exception {
        mvc.perform(post("/api/reservas").with(conRol("VISITANTE")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    // --- POST: 400 -------------------------------------------------------------------------------

    @Test
    void siFaltaUnCampoEs400ConElCampo() throws Exception {
        crear("""
                { "objetoId": 6, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/validacion"))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/api/reservas"))
                .andExpect(jsonPath("$.errores[0].campo").value("equipoId"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0013, punto 4: sin este control, HorizonsAdapter lo rechazaría y el pedido terminaría en 500. */
    @Test
    void unInicioConSegundosEs400() throws Exception {
        crear("""
                { "equipoId": 3, "objetoId": 6, "inicio": "2026-11-15T02:00:30Z", "fin": "2026-11-15T04:00:00Z" }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("instantesEnMinutoExacto"));
        verifyNoInteractions(servicio);
    }

    /**
     * Cuerpo que no se puede leer: commons no nombra un campo (decisión 0022, punto 4). Solo se comprueba que errores
     * sea una lista, no que esté vacía, para que un cambio de commons que nombre el campo no rompa este test.
     */
    @Test
    void unJsonMalFormadoEs400() throws Exception {
        crear("{ esto no es JSON")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores").isArray());
        verifyNoInteractions(servicio);
    }

    /** Igual que el JSON mal formado: con Content-Type JSON y sin cuerpo, Spring no tiene qué leer. */
    @Test
    void unCuerpoAusenteEs400() throws Exception {
        crear("")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores").isArray());
        verifyNoInteractions(servicio);
    }

    /** Jackson no puede leer "tres" como Long: es un cuerpo ilegible para commons (0022, punto 4). */
    @Test
    void unCampoConElTipoEquivocadoEs400() throws Exception {
        crear("""
                { "equipoId": "tres", "objetoId": 6, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores").isArray());
        verifyNoInteractions(servicio);
    }

    /**
     * Traducción de commons (decisión 0002): si FranjaHorariaInvalidaException llega desde el servicio, sale 400. Con
     * el pedido de A.5, que es válido, y la excepción simulada. El cuerpo invertido de verdad lo rechaza antes
     * ReservaPedido.isInicioAnteriorAlFin (crearConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio).
     */
    @Test
    void unInicioPosteriorAlFinEs400() throws Exception {
        when(servicio.crear(any(), any())).thenThrow(new FranjaHorariaInvalidaException("El inicio tiene que ser anterior al fin"));

        crear(PEDIDO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
    }

    /** Franja semiabierta (plan 2.1): el inicio igual al fin también es inválido. Inicio fijo a las 02:00. */
    @ParameterizedTest
    @ValueSource(strings = { "2026-11-15T01:00:00Z", "2026-11-15T02:00:00Z" })
    void crearConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio(String fin) throws Exception {
        crear(pedidoConFin(fin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("inicioAnteriorAlFin"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("El inicio tiene que ser anterior al fin"));
        verify(servicio, never()).crear(any(), any());
    }

    // --- POST: errores del servicio, con el formato de A.4 ----------------------------------------

    @Test
    void unaReglaVioladaEs422ConReglaYCodigo() throws Exception {
        when(servicio.crear(any(), any())).thenThrow(
                new ReglaNegocioException("R13", "R13_ANTICIPACION", "El turno empieza demasiado pronto"));

        crear(PEDIDO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/regla-negocio"))
                .andExpect(jsonPath("$.title").value("Regla de negocio violada"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("El turno empieza demasiado pronto"))
                .andExpect(jsonPath("$.instance").value("/api/reservas"))
                .andExpect(jsonPath("$.codigo").value("R13_ANTICIPACION"))
                .andExpect(jsonPath("$.regla").value("R13"));
    }

    @Test
    void unSolapamientoEs409() throws Exception {
        when(servicio.crear(any(), any())).thenThrow(new ConflictoException("SOLAPAMIENTO", "El equipo ya está reservado"));

        crear(PEDIDO).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SOLAPAMIENTO"));
    }

    @Test
    void unEquipoInexistenteEs404() throws Exception {
        when(servicio.crear(any(), any())).thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe"));

        crear(PEDIDO).andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"));
    }

    @Test
    void conUnServicioCaidoEs503() throws Exception {
        when(servicio.crear(any(), any())).thenThrow(
                new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()));

        crear(PEDIDO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));
    }

    // --- GET: la lista -----------------------------------------------------------------------------

    /** VISITANTE no cambia nada: lo tienen todos los usuarios del realm (dominio §9). */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "SOCIO,VISITANTE" })
    void unSocioListaConElSubDelTokenYSinVerTodas(String roles) throws Exception {
        when(servicio.listar(SOCIO, false)).thenReturn(List.of(RESERVA));

        mvc.perform(get("/api/reservas").with(conRoles(roles)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(42))
                .andExpect(jsonPath("$[0].socioId").value(SOCIO))
                .andExpect(jsonPath("$[0].estado").value("CONFIRMADA"));
    }

    /** Decisión 0014, punto 4: con INSTRUCTOR o COMISION ve todas, aunque también tenga SOCIO. */
    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "SOCIO,INSTRUCTOR", "SOCIO,COMISION", "INSTRUCTOR,VISITANTE" })
    void conInstructorOComisionListaViendoTodas(String roles) throws Exception {
        when(servicio.listar(SOCIO, true)).thenReturn(List.of(RESERVA));

        mvc.perform(get("/api/reservas").with(conRoles(roles)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(42));
    }

    @Test
    void sinReservasLaListaEstaVacia() throws Exception {
        when(servicio.listar(SOCIO, false)).thenReturn(List.of());

        mvc.perform(get("/api/reservas").with(socio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    /** Dominio §9: un VISITANTE no consulta reservas. SERVICIO es solo para los endpoints internos. */
    @ParameterizedTest
    @ValueSource(strings = { "VISITANTE", "SERVICIO" })
    void conOtroRolListarEs403(String rol) throws Exception {
        mvc.perform(get("/api/reservas").with(conRol(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value("/api/reservas"));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenListarEs401() throws Exception {
        mvc.perform(get("/api/reservas"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    // --- GET: una reserva ---------------------------------------------------------------------------

    @Test
    void consultarResponde200ConElJsonDeA5() throws Exception {
        when(servicio.consultar(42L, SOCIO, false)).thenReturn(RESERVA);

        mvc.perform(get("/api/reservas/42").with(socio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.socioId").value(SOCIO))
                .andExpect(jsonPath("$.categoriaSocio").value("PLENO"))
                .andExpect(jsonPath("$.equipoId").value(3))
                .andExpect(jsonPath("$.objetoId").value(6))
                .andExpect(jsonPath("$.sitioId").value(1))
                .andExpect(jsonPath("$.inicio").value("2026-11-15T02:00:00Z"))
                .andExpect(jsonPath("$.fin").value("2026-11-15T04:00:00Z"))
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"))
                .andExpect(jsonPath("$.advertencias[0]").value("RIESGO_ROCIO"))
                .andExpect(jsonPath("$.motivoCancelacion").isEmpty())
                .andExpect(jsonPath("$.cierreAutomatico").value(false))
                .andExpect(jsonPath("$.asistio").isEmpty())
                .andExpect(jsonPath("$.horasUso").isEmpty())
                .andExpect(jsonPath("$.ultimaEvaluacion.veredicto").value("FACTIBLE"))
                .andExpect(jsonPath("$.ultimoAviso.mensaje").value("Tu reserva quedó confirmada"))
                .andExpect(jsonPath("$.creadaEn").value("2026-10-22T21:15:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "SOCIO,VISITANTE" })
    void unSocioConsultaSinVerTodas(String roles) throws Exception {
        when(servicio.consultar(42L, SOCIO, false)).thenReturn(RESERVA);

        mvc.perform(get("/api/reservas/42").with(conRoles(roles))).andExpect(status().isOk());

        verify(servicio).consultar(42L, SOCIO, false);
    }

    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "SOCIO,INSTRUCTOR", "SOCIO,COMISION" })
    void conInstructorOComisionConsultaViendoTodas(String roles) throws Exception {
        when(servicio.consultar(42L, SOCIO, true)).thenReturn(RESERVA);

        mvc.perform(get("/api/reservas/42").with(conRoles(roles))).andExpect(status().isOk());

        verify(servicio).consultar(42L, SOCIO, true);
    }

    @ParameterizedTest
    @ValueSource(strings = { "VISITANTE", "SERVICIO" })
    void conOtroRolConsultarEs403(String rol) throws Exception {
        mvc.perform(get("/api/reservas/42").with(conRol(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenConsultarEs401() throws Exception {
        mvc.perform(get("/api/reservas/42"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** R15 y plan 2.1: el rol alcanzó, y el 403 lo decide el servicio al comparar el dueño. */
    @Test
    void consultarUnaAjenaEs403() throws Exception {
        when(servicio.consultar(42L, SOCIO, false)).thenThrow(new ProhibidoException("Solo tus propias reservas"));

        mvc.perform(get("/api/reservas/42").with(socio()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/prohibido"))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value("/api/reservas/42"));
    }

    @Test
    void consultarUnaInexistenteEs404() throws Exception {
        when(servicio.consultar(42L, SOCIO, false)).thenThrow(new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA", "No existe"));

        mvc.perform(get("/api/reservas/42").with(socio()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RESERVA_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.instance").value("/api/reservas/42"));
    }

    @Test
    void consultarConUnIdQueNoEsUnNumeroEs400() throws Exception {
        esperar400DelId(mvc.perform(get("/api/reservas/abc").with(socio())));
        verifyNoInteractions(servicio);
    }

    // --- PUT -------------------------------------------------------------------------------------

    @Test
    void modificarResponde200ConElIdDeLaRutaYElSocioDelToken() throws Exception {
        when(servicio.modificar(42L, SOCIO, PEDIDO_LEIDO)).thenReturn(RESERVA);

        modificar(PEDIDO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "VISITANTE" })
    void conOtroRolModificarEs403(String rol) throws Exception {
        mvc.perform(put("/api/reservas/42").with(conRol(rol)).contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenModificarEs401() throws Exception {
        mvc.perform(put("/api/reservas/42").contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** Un error por campo obligatorio, ordenados por campo (commons, Problemas.validacion). */
    @Test
    void modificarConUnCuerpoInvalidoEs400() throws Exception {
        modificar("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(4))
                .andExpect(jsonPath("$.errores[0].campo").value("equipoId"))
                .andExpect(jsonPath("$.errores[1].campo").value("fin"))
                .andExpect(jsonPath("$.errores[2].campo").value("inicio"))
                .andExpect(jsonPath("$.errores[3].campo").value("objetoId"));
        verifyNoInteractions(servicio);
    }

    @Test
    void unIdQueNoEsUnNumeroEs400() throws Exception {
        esperar400DelId(mvc.perform(put("/api/reservas/abc").with(socio())
                .contentType(MediaType.APPLICATION_JSON).content(PEDIDO)));
        verifyNoInteractions(servicio);
    }

    /** El PUT usa el mismo ReservaPedido que el POST: el minuto exacto también se controla (0013, punto 4). */
    @Test
    void modificarConUnInicioConSegundosEs400() throws Exception {
        modificar("""
                { "equipoId": 3, "objetoId": 6, "inicio": "2026-11-15T02:00:30Z", "fin": "2026-11-15T04:00:00Z" }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("instantesEnMinutoExacto"));
        verifyNoInteractions(servicio);
    }

    /**
     * Sale al validar el cuerpo, antes de que el servicio busque la reserva: con este cuerpo ya no se llega al 404, al
     * 403 de una ajena, al 409 de un estado inválido ni al 422 de R15 (documento 17 de D, sección 4.1).
     */
    @ParameterizedTest
    @ValueSource(strings = { "2026-11-15T01:00:00Z", "2026-11-15T02:00:00Z" })
    void modificarConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio(String fin) throws Exception {
        modificar(pedidoConFin(fin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("inicioAnteriorAlFin"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("El inicio tiene que ser anterior al fin"));
        verify(servicio, never()).modificar(any(), any(), any());
    }

    /** Plan 2.1: reserva ajena, 403 PROHIBIDO. El rol alcanzó: lo decide el servicio al comparar el dueño. */
    @Test
    void unaReservaAjenaEs403() throws Exception {
        when(servicio.modificar(any(), any(), any())).thenThrow(new ProhibidoException("Solo tus propias reservas"));

        modificar(PEDIDO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value("/api/reservas/42"));
    }

    @Test
    void unaReservaInexistenteEs404() throws Exception {
        when(servicio.modificar(any(), any(), any())).thenThrow(new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA", "No existe"));

        modificar(PEDIDO).andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("RESERVA_NO_ENCONTRADA"));
    }

    @Test
    void unEstadoInvalidoEs409() throws Exception {
        when(servicio.modificar(any(), any(), any())).thenThrow(new ConflictoException("TRANSICION_INVALIDA", "No se puede modificar"));

        modificar(PEDIDO).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }

    @Test
    void fueraDePlazoEs422ConReglaR15() throws Exception {
        when(servicio.modificar(any(), any(), any())).thenThrow(
                new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO", "Ya no se puede modificar"));

        modificar(PEDIDO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R15_FUERA_DE_PLAZO"))
                .andExpect(jsonPath("$.regla").value("R15"));
    }

    // --- POST: cancelación -------------------------------------------------------------------------

    private static final String CANCELACION = "/api/reservas/42/cancelacion";

    /** La respuesta de A.5, después de cancelar. El último aviso no cambia (decisión 0014, punto 6). */
    private static final ReservaDTO CANCELADA = new ReservaDTO(42L, SOCIO, CategoriaSocio.PLENO, 3L, 6L, 1L, INICIO, FIN,
            EstadoReserva.CANCELADA, List.of(), MotivoCancelacion.SOCIO, false, null, null,
            new UltimaEvaluacion(Veredicto.FACTIBLE, null, null, null, CREADA_EN),
            new Aviso("Tu reserva quedó confirmada", CREADA_EN), CREADA_EN);

    private ResultActions cancelar() throws Exception {
        return mvc.perform(post(CANCELACION).with(socio()));
    }

    /** Decisión 0014, punto 2: sin cuerpo, 200 con la reserva. */
    @Test
    void cancelarResponde200ConLaReservaCancelada() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenReturn(CANCELADA);

        cancelar()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.socioId").value(SOCIO))
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.motivoCancelacion").value("SOCIO"))
                .andExpect(jsonPath("$.ultimoAviso.mensaje").value("Tu reserva quedó confirmada"));
    }

    /** Decisión 0014, punto 4: otro rol además de SOCIO no da ningún permiso; el dueño lo controla el servicio. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "SOCIO,VISITANTE", "SOCIO,INSTRUCTOR", "SOCIO,COMISION" })
    void conRolSocioCancelaConElIdDeLaRutaYElSubDelToken(String roles) throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenReturn(CANCELADA);

        mvc.perform(post(CANCELACION).with(conRoles(roles))).andExpect(status().isOk());

        verify(servicio).cancelar(42L, SOCIO);
    }

    /** Dominio §9: cancelar es solo del SOCIO. */
    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION", "VISITANTE", "SERVICIO" })
    void conOtroRolCancelarEs403(String rol) throws Exception {
        mvc.perform(post(CANCELACION).with(conRol(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenCancelarEs401() throws Exception {
        mvc.perform(post(CANCELACION))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0014, punto 2: el cliente no puede elegir el motivo. Un cuerpo se ignora. */
    @Test
    void cancelarIgnoraUnCuerpoConOtroMotivo() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenReturn(CANCELADA);

        mvc.perform(post(CANCELACION).with(socio()).contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"motivo\": \"CLIMA\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivoCancelacion").value("SOCIO"));

        verify(servicio).cancelar(42L, SOCIO);
    }

    @Test
    void cancelarConUnIdQueNoEsUnNumeroEs400() throws Exception {
        esperar400DelId(mvc.perform(post("/api/reservas/abc/cancelacion").with(socio())));
        verifyNoInteractions(servicio);
    }

    /** R15 y plan 2.1: el rol alcanzó, y el 403 lo decide el servicio al comparar el dueño. */
    @Test
    void cancelarUnaAjenaEs403() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(new ProhibidoException("Solo tus propias reservas"));

        cancelar()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/prohibido"))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
    }

    @Test
    void cancelarUnaInexistenteEs404() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA", "No existe"));

        cancelar()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RESERVA_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
    }

    /** Decisión 0014, punto 5: el 404 de ms-socios llega sin traducir. */
    @Test
    void siMsSociosNoConoceAlSocioCancelarEs404() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe"));

        cancelar()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"));
    }

    /** Plan 9.2: el estado no acepta cancelar y el manejador de commons lo convierte en 409. */
    @Test
    void cancelarEnUnEstadoInvalidoEs409() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(
                new ConflictoException("TRANSICION_INVALIDA", "No se puede cancelar: la reserva está FINALIZADA"));

        cancelar()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/conflicto"))
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"))
                .andExpect(jsonPath("$.detail").value("No se puede cancelar: la reserva está FINALIZADA"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
    }

    @Test
    void cancelarFueraDePlazoEs422ConReglaR15() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(
                new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO", "El turno ya empezó"));

        cancelar()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R15_FUERA_DE_PLAZO"))
                .andExpect(jsonPath("$.regla").value("R15"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
    }

    /** Dominio §8: ms-socios no responde en una cancelación tardía. */
    @Test
    void conMsSociosCaidoCancelarEs503() throws Exception {
        when(servicio.cancelar(42L, SOCIO)).thenThrow(
                new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()));

        cancelar()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.instance").value(CANCELACION));
    }
}

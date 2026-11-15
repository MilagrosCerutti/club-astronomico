package ar.edu.utn.frc.club.observaciones.noche;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;

/**
 * Rutas, roles, identidad y formato de los errores de las inscripciones (Anexo A.4 y Anexo A.5), con el servicio
 * simulado. Las reglas las prueban InscripcionServiceInscribirTest e InscripcionServiceCancelarTest.
 */
@WebMvcTest(InscripcionController.class)
@Import(SeguridadConfig.class)
class InscripcionControllerTest {

    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";
    private static final String INSCRIBIR = "/api/noches/7/inscripciones";
    private static final String CANCELAR = "/api/noches/7/inscripciones/11/cancelacion";
    private static final String MIAS = "/api/noches/inscripciones/mias";
    private static final Instant FECHA = Instant.parse("2026-11-20T00:00:00Z");
    private static final InscripcionDTO CONFIRMADA = new InscripcionDTO(11L, 7L, VISITANTE, EstadoInscripcion.CONFIRMADA, 3,
            new Aviso("Tu inscripción quedó confirmada", FECHA));
    private static final InscripcionDTO CANCELADA = new InscripcionDTO(11L, 7L, VISITANTE, EstadoInscripcion.CANCELADA, 3,
            new Aviso("Tu inscripción quedó confirmada", FECHA));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InscripcionService servicio;

    private static JwtRequestPostProcessor conRoles(String... roles) {
        GrantedAuthority[] autoridades = Arrays.stream(roles)
                .map(rol -> new SimpleGrantedAuthority("ROLE_" + rol))
                .toArray(GrantedAuthority[]::new);
        return jwt().jwt(j -> j.subject(VISITANTE)).authorities(autoridades);
    }

    private static JwtRequestPostProcessor visitante() {
        return conRoles("VISITANTE");
    }

    // --- Inscribirse: éxito ------------------------------------------------------------------------

    /** Decisión 0026, punto 10: 201 con el DTO y sin Location. */
    @Test
    void inscribirResponde201SinLocationYConElJsonDelAnexoA5() throws Exception {
        when(servicio.inscribir(7L, VISITANTE)).thenReturn(CONFIRMADA);

        mvc.perform(post(INSCRIBIR).with(visitante()))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.nocheId").value(7))
                .andExpect(jsonPath("$.visitanteSub").value(VISITANTE))
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"))
                .andExpect(jsonPath("$.orden").value(3))
                .andExpect(jsonPath("$.ultimoAviso.mensaje").value("Tu inscripción quedó confirmada"))
                .andExpect(jsonPath("$.ultimoAviso.fecha").value("2026-11-20T00:00:00Z"));
    }

    /** Dominio §9: VISITANTE es el rol por defecto del realm, así que un socio también se inscribe. */
    @Test
    void unSocioConElRolVisitanteSeInscribe() throws Exception {
        when(servicio.inscribir(7L, VISITANTE)).thenReturn(CONFIRMADA);

        mvc.perform(post(INSCRIBIR).with(conRoles("SOCIO", "VISITANTE")))
                .andExpect(status().isCreated());

        verify(servicio).inscribir(7L, VISITANTE);
    }

    /** La persona es la del token, nunca un campo del cuerpo. */
    @Test
    void unCuerpoConOtraPersonaSeIgnora() throws Exception {
        when(servicio.inscribir(7L, VISITANTE)).thenReturn(CONFIRMADA);

        mvc.perform(post(INSCRIBIR).with(visitante()).contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"visitanteSub\": \"otra-persona\" }"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.visitanteSub").value(VISITANTE));

        verify(servicio).inscribir(7L, VISITANTE);
    }

    // --- Inscribirse: rol, token y ruta ------------------------------------------------------------

    /** Dominio §9: los permisos se controlan por rol, y sin VISITANTE no alcanza. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "SERVICIO" })
    void sinElRolVisitanteInscribirEs403(String rol) throws Exception {
        mvc.perform(post(INSCRIBIR).with(conRoles(rol)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(INSCRIBIR));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenInscribirEs401() throws Exception {
        mvc.perform(post(INSCRIBIR))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void inscribirConUnIdNoNumericoEs400() throws Exception {
        mvc.perform(post("/api/noches/abc/inscripciones").with(visitante()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verifyNoInteractions(servicio);
    }

    // --- Inscribirse: errores del servicio ---------------------------------------------------------

    @Test
    void inscribirEnUnaNocheInexistenteEs404() throws Exception {
        when(servicio.inscribir(7L, VISITANTE))
                .thenThrow(new RecursoNoEncontradoException("NOCHE_NO_ENCONTRADA", "No existe la noche 7"));

        mvc.perform(post(INSCRIBIR).with(visitante()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NOCHE_NO_ENCONTRADA"));
    }

    @Test
    void unaSegundaInscripcionEs409() throws Exception {
        when(servicio.inscribir(7L, VISITANTE))
                .thenThrow(new ConflictoException("INSCRIPCION_DUPLICADA", "Ya tenés una inscripción en la noche 7"));

        mvc.perform(post(INSCRIBIR).with(visitante()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("INSCRIPCION_DUPLICADA"));
    }

    @Test
    void inscribirDespuesDelInicioEs422ConLaRegla() throws Exception {
        when(servicio.inscribir(7L, VISITANTE))
                .thenThrow(new ReglaNegocioException("R18", "R18_NOCHE_INICIADA", "La noche ya empezó"));

        mvc.perform(post(INSCRIBIR).with(visitante()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R18_NOCHE_INICIADA"))
                .andExpect(jsonPath("$.regla").value("R18"));
    }

    // --- Cancelar: éxito ---------------------------------------------------------------------------

    /** Decisión 0026, punto 10: 200 con el recurso cambiado. */
    @Test
    void cancelarResponde200ConElDTO() throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE)).thenReturn(CANCELADA);

        mvc.perform(post(CANCELAR).with(visitante()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.nocheId").value(7))
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.orden").value(3));
    }

    @Test
    void unSocioConElRolVisitanteCancela() throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE)).thenReturn(CANCELADA);

        mvc.perform(post(CANCELAR).with(conRoles("SOCIO", "VISITANTE")))
                .andExpect(status().isOk());

        verify(servicio).cancelar(7L, 11L, VISITANTE);
    }

    // --- Cancelar: rol, token y ruta ---------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "SERVICIO" })
    void sinElRolVisitanteCancelarEs403(String rol) throws Exception {
        mvc.perform(post(CANCELAR).with(conRoles(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(CANCELAR));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenCancelarEs401() throws Exception {
        mvc.perform(post(CANCELAR))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @CsvSource({ "/api/noches/abc/inscripciones/11/cancelacion, id", "/api/noches/7/inscripciones/abc/cancelacion, iid" })
    void cancelarConUnIdNoNumericoEs400(String ruta, String campo) throws Exception {
        mvc.perform(post(ruta).with(visitante()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value(campo));
        verifyNoInteractions(servicio);
    }

    // --- Cancelar: errores del servicio ------------------------------------------------------------

    /** Anexo A.4: una inscripción ajena es 403 PROHIBIDO, como una reserva ajena. */
    @Test
    void cancelarUnaAjenaEs403() throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE))
                .thenThrow(new ProhibidoException("Solo podés cancelar tus propias inscripciones"));

        mvc.perform(post(CANCELAR).with(visitante()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "NOCHE_NO_ENCONTRADA", "INSCRIPCION_NO_ENCONTRADA" })
    void cancelarAlgoInexistenteEs404(String codigo) throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE)).thenThrow(new RecursoNoEncontradoException(codigo, "No existe"));

        mvc.perform(post(CANCELAR).with(visitante()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value(codigo));
    }

    @Test
    void cancelarUnaYaCanceladaEs409() throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE))
                .thenThrow(new ConflictoException("TRANSICION_INVALIDA", "No se puede cancelar: la inscripción está CANCELADA"));

        mvc.perform(post(CANCELAR).with(visitante()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }

    @Test
    void cancelarDespuesDelInicioEs422ConLaRegla() throws Exception {
        when(servicio.cancelar(7L, 11L, VISITANTE))
                .thenThrow(new ReglaNegocioException("R18", "R18_NOCHE_INICIADA", "La noche ya empezó"));

        mvc.perform(post(CANCELAR).with(visitante()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R18_NOCHE_INICIADA"))
                .andExpect(jsonPath("$.regla").value("R18"));
    }

    // --- Inscriptos de una noche -------------------------------------------------------------------

    /** Dominio §9: INSTRUCTOR y COMISION. El orden de la lista es el que devuelve el servicio. */
    @ParameterizedTest
    @ValueSource(strings = { "INSTRUCTOR", "COMISION" })
    void losInscriptosDeUnaNocheResponden200(String rol) throws Exception {
        when(servicio.listarDeNoche(7L)).thenReturn(List.of(CONFIRMADA, CANCELADA));

        mvc.perform(get(INSCRIBIR).with(conRoles(rol)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(11))
                .andExpect(jsonPath("$[0].nocheId").value(7))
                .andExpect(jsonPath("$[0].visitanteSub").value(VISITANTE))
                .andExpect(jsonPath("$[0].estado").value("CONFIRMADA"))
                .andExpect(jsonPath("$[0].orden").value(3))
                .andExpect(jsonPath("$[0].ultimoAviso.mensaje").value("Tu inscripción quedó confirmada"))
                .andExpect(jsonPath("$[1].estado").value("CANCELADA"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "VISITANTE", "SERVICIO" })
    void conOtroRolLosInscriptosSon403(String rol) throws Exception {
        mvc.perform(get(INSCRIBIR).with(conRoles(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(INSCRIBIR));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenLosInscriptosSon401() throws Exception {
        mvc.perform(get(INSCRIBIR))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void losInscriptosConUnIdNoNumericoSon400() throws Exception {
        mvc.perform(get("/api/noches/abc/inscripciones").with(conRoles("INSTRUCTOR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verifyNoInteractions(servicio);
    }

    @Test
    void losInscriptosDeUnaNocheInexistenteSon404() throws Exception {
        when(servicio.listarDeNoche(7L))
                .thenThrow(new RecursoNoEncontradoException("NOCHE_NO_ENCONTRADA", "No existe la noche 7"));

        mvc.perform(get(INSCRIBIR).with(conRoles("COMISION")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NOCHE_NO_ENCONTRADA"));
    }

    // --- Mis inscripciones -------------------------------------------------------------------------

    /** La persona sale del token. La ruta no cae en /{id}/inscripciones ni en /api/noches/{id}. */
    @Test
    void misInscripcionesResponden200ConLasDelToken() throws Exception {
        when(servicio.listarPropias(VISITANTE)).thenReturn(List.of(CONFIRMADA, CANCELADA));

        mvc.perform(get(MIAS).with(visitante()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].visitanteSub").value(VISITANTE))
                .andExpect(jsonPath("$[1].estado").value("CANCELADA"));

        verify(servicio).listarPropias(VISITANTE);
    }

    @Test
    void sinInscripcionesLaListaEstaVacia() throws Exception {
        when(servicio.listarPropias(VISITANTE)).thenReturn(List.of());

        mvc.perform(get(MIAS).with(visitante()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    /** Dominio §9: un socio tiene también el rol VISITANTE. */
    @Test
    void unSocioConElRolVisitanteVeSusInscripciones() throws Exception {
        when(servicio.listarPropias(VISITANTE)).thenReturn(List.of(CONFIRMADA));

        mvc.perform(get(MIAS).with(conRoles("SOCIO", "VISITANTE")))
                .andExpect(status().isOk());

        verify(servicio).listarPropias(VISITANTE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "SERVICIO" })
    void sinElRolVisitanteMisInscripcionesSon403(String rol) throws Exception {
        mvc.perform(get(MIAS).with(conRoles(rol)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(MIAS));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenMisInscripcionesSon401() throws Exception {
        mvc.perform(get(MIAS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }
}

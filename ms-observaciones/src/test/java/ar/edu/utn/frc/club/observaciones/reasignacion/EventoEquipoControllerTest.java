package ar.edu.utn.frc.club.observaciones.reasignacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;

/**
 * Ruta, rol, validación y respuestas (Anexo A.3), con el servicio simulado. El JSON es el de docs/contratos/eventos.md,
 * el mismo que ObservacionesClientTest compara en ms-equipamiento: si cambia de un lado, este test o aquel se rompe.
 */
@WebMvcTest(EventoEquipoController.class)
@Import(SeguridadConfig.class)
class EventoEquipoControllerTest {

    private static final String RUTA = "/internal/eventos/equipos-no-operativos";

    /** El ejemplo de A.3. */
    private static final String EVENTO = """
            {
              "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10",
              "equipoId": 3,
              "estadoNuevo": "FUERA_DE_SERVICIO",
              "motivo": "DANIO",
              "ocurridoEn": "2026-10-30T23:40:00Z"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReasignacionService servicio;

    private ResultActions avisar(String rol, String cuerpo) throws Exception {
        return mvc.perform(post(RUTA).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol)))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    // --- Éxito -------------------------------------------------------------------------------------

    /** A.3: 202 sin cuerpo, después de procesar. */
    @Test
    void responde202SinCuerpoDespuesDeProcesar() throws Exception {
        avisar("SERVICIO", EVENTO)
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(servicio).procesarEquipoNoOperativo(3L);
    }

    @Test
    void aceptaElOtroEstadoYElOtroMotivo() throws Exception {
        avisar("SERVICIO", """
                { "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10", "equipoId": 4, "estadoNuevo": "EN_MANTENIMIENTO",
                  "motivo": "MANTENIMIENTO", "ocurridoEn": "2026-10-30T23:40:00Z" }
                """).andExpect(status().isAccepted());

        verify(servicio).procesarEquipoNoOperativo(4L);
    }

    // --- Rol y token -------------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "VISITANTE" })
    void conOtroRolEs403(String rol) throws Exception {
        avisar(rol, EVENTO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(RUTA));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(EVENTO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    // --- 400 ---------------------------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "eventoId,El id del evento es obligatorio,'{ \"equipoId\": 3, \"estadoNuevo\": \"FUERA_DE_SERVICIO\", \"motivo\": \"DANIO\", \"ocurridoEn\": \"2026-10-30T23:40:00Z\" }'",
            "equipoId,El equipo es obligatorio,'{ \"eventoId\": \"0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10\", \"estadoNuevo\": \"FUERA_DE_SERVICIO\", \"motivo\": \"DANIO\", \"ocurridoEn\": \"2026-10-30T23:40:00Z\" }'",
            "estadoNuevo,El estado nuevo es obligatorio,'{ \"eventoId\": \"0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10\", \"equipoId\": 3, \"motivo\": \"DANIO\", \"ocurridoEn\": \"2026-10-30T23:40:00Z\" }'",
            "motivo,El motivo es obligatorio,'{ \"eventoId\": \"0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10\", \"equipoId\": 3, \"estadoNuevo\": \"FUERA_DE_SERVICIO\", \"ocurridoEn\": \"2026-10-30T23:40:00Z\" }'",
            "ocurridoEn,La fecha es obligatoria,'{ \"eventoId\": \"0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10\", \"equipoId\": 3, \"estadoNuevo\": \"FUERA_DE_SERVICIO\", \"motivo\": \"DANIO\" }'"
    })
    void siFaltaUnCampoEs400ConEseCampo(String campo, String mensaje, String cuerpo) throws Exception {
        avisar("SERVICIO", cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value(campo))
                .andExpect(jsonPath("$.errores[0].mensaje").value(mensaje));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{ \"equipoId\": ", "",
            "{ \"eventoId\": \"0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10\", \"equipoId\": 3, \"estadoNuevo\": \"ROTO\", \"motivo\": \"DANIO\", \"ocurridoEn\": \"2026-10-30T23:40:00Z\" }" })
    void unCuerpoQueNoSePuedeLeerEs400(String cuerpo) throws Exception {
        avisar("SERVICIO", cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    // --- 5xx: ms-equipamiento reintenta (decisión 0018, punto 9) ---------------------------------------

    /** quitarEquipo lanza si falla alguna noche (decisión 0028, punto 11). */
    @Test
    void siFallaQuitarEquipoEs500() throws Exception {
        doThrow(new IllegalStateException("falla simulada de quitarEquipo")).when(servicio).procesarEquipoNoOperativo(any());

        avisar("SERVICIO", EVENTO)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));
    }

    @Test
    void siFaltaElBeanDeQuitarEquipoEs500() throws Exception {
        doThrow(new NoSuchBeanDefinitionException(NochePublicaService.class)).when(servicio).procesarEquipoNoOperativo(any());

        avisar("SERVICIO", EVENTO)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));
    }

    @Test
    void unaExcepcionDeServicioNoDisponibleEs503() throws Exception {
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null))
                .when(servicio).procesarEquipoNoOperativo(any());

        avisar("SERVICIO", EVENTO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));
    }
}

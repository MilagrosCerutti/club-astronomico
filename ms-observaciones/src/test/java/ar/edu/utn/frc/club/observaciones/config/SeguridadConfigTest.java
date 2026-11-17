package ar.edu.utn.frc.club.observaciones.config;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.observaciones.reserva.ReservaController;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaService;

/**
 * Las respuestas de seguridad de ms-observaciones con el JSON completo de A.4, en modo estricto (documento 18).
 * Usa un endpoint de ReservaController sin modificarlo. El servicio es un mock: ningún pedido llega a usarlo.
 */
@WebMvcTest(ReservaController.class)
@Import(SeguridadConfig.class)
class SeguridadConfigTest {

    /** El 403 de @PreAuthorize: lo responde el manejador global de commons (ManejadorGlobalErrores). */
    private static final String CUERPO_403 = """
            {
              "type": "https://club-astronomico.local/errores/prohibido",
              "title": "Acceso prohibido",
              "status": 403,
              "detail": "No tiene permiso para realizar esta operación",
              "instance": "/api/reservas/7",
              "codigo": "PROHIBIDO"
            }
            """;

    /** El 401 de RespuestasSeguridad de commons, el mismo de PingControllerTest con otra instance. */
    private static final String CUERPO_401 = """
            {
              "type": "https://club-astronomico.local/errores/no-autenticado",
              "title": "No autenticado",
              "status": 401,
              "detail": "Se requiere un token válido para acceder a este recurso",
              "instance": "/api/reservas/7",
              "codigo": "NO_AUTENTICADO"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private WebApplicationContext contexto;

    /** HttpSecurity es un bean prototype: cada getObject() devuelve uno nuevo, sin configurar por SeguridadConfig. */
    @Autowired
    private ObjectProvider<HttpSecurity> httpSecurity;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ReservaService servicio;

    /**
     * Dominio §9: VISITANTE no consulta reservas. Sin cuerpo, para que la validación no pueda responder 400 antes.
     * Lo rechaza @PreAuthorize dentro de la llamada al controller, así que lo responde el manejador global y no el
     * accessDeniedHandler del filtro: el filtro solo pide authenticated(), y no rechaza por rol.
     */
    @Test
    void conUnRolSinPermisoResponde403ConElProblemDetailCompleto() throws Exception {
        MvcResult resultado = mvc.perform(get("/api/reservas/7")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VISITANTE"))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andReturn();

        JSONAssert.assertEquals(CUERPO_403, resultado.getResponse().getContentAsString(StandardCharsets.UTF_8), true);
        verifyNoInteractions(servicio);
    }

    /**
     * Escenario armado a propósito: antes de que SeguridadConfig arme la cadena, se suma httpBasic, que registra un
     * segundo entry point. Con la línea de exceptionHandling, el 401 sigue saliendo con el ProblemDetail. Sin ella,
     * Spring Security elige entre los registrados, toma el primero (el de Basic) y el 401 sale sin cuerpo y con
     * "WWW-Authenticate: Basic": este test falla. Prueba que la línea fija el entry point. No cubre su
     * accessDeniedHandler, porque Basic no registra ninguno.
     * Con SeguridadConfig tal cual no hay test posible: el resource server registra la misma RespuestasSeguridad como
     * entry point por defecto, y si exceptionHandling no fija uno, Spring usa el único registrado (documento 18).
     */
    @Test
    void conOtroEntryPointRegistradoElDeExceptionHandlingSigueRespondiendoElSinToken() throws Exception {
        HttpSecurity http = httpSecurity.getObject();
        http.httpBasic(Customizer.withDefaults());
        SecurityFilterChain cadena = new SeguridadConfig().filtroSeguridad(http, objectMapper);
        MockMvc conBasic = MockMvcBuilders.webAppContextSetup(contexto).addFilters(new FilterChainProxy(cadena)).build();

        MvcResult resultado = conBasic.perform(get("/api/reservas/7"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();

        JSONAssert.assertEquals(CUERPO_401, resultado.getResponse().getContentAsString(StandardCharsets.UTF_8), true);
        verifyNoInteractions(servicio);
    }
}

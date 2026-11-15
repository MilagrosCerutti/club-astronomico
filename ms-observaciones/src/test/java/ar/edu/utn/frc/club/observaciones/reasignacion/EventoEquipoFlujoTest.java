package ar.edu.utn.frc.club.observaciones.reasignacion;

import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.AHORA;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_A_ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B_ID;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.SOCIO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.TURNO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.enEstado;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.habilitado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * El endpoint de punta a punta dentro del servicio: HTTP, seguridad, servicio, selector y PostgreSQL. El JWT lo arma
 * spring-security-test. Lo que no se prueba acá: ms-equipamiento real y el token de club-servicio (colección E2E).
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, EventoEquipoFlujoTest.RelojFijo.class })
class EventoEquipoFlujoTest {

    private static final String RUTA = "/internal/eventos/equipos-no-operativos";
    private static final String EVENTO = """
            { "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10", "equipoId": 3, "estadoNuevo": "FUERA_DE_SERVICIO",
              "motivo": "DANIO", "ocurridoEn": "2026-10-30T23:40:00Z" }
            """;

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ReservaRepository repositorio;

    @MockitoBean
    private EquipamientoClient equipamiento;
    @MockitoBean
    private SociosClient socios;
    @MockitoBean
    private NochePublicaService noches;

    @BeforeEach
    void elDobsonAEstaRotoYElBEsElEquivalente() {
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_ROTO);
        when(equipamiento.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO)).thenReturn(List.of(DOBSON_B));
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(habilitado());
    }

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
    }

    private Long guardada() {
        return repositorio.save(enEstado(EstadoReserva.CONFIRMADA, TURNO)).getId();
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    private ResultActions avisar(String rol) throws Exception {
        return mvc.perform(post(RUTA).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol)))
                .contentType(MediaType.APPLICATION_JSON).content(EVENTO));
    }

    /**
     * Decisión 0029, punto 1: si en la consulta del final ms-equipamiento responde que el equipo no existe, no se sabe
     * su estado. No se toca ninguna noche y el 404 de EquipamientoClient sale tal cual: el evento no se entrega.
     */
    @Test
    void siElEquipoNoExisteEs404YNoSeQuitaDeSusNoches() throws Exception {
        when(equipamiento.obtenerEquipo(ROTO))
                .thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo " + ROTO));

        avisar("SERVICIO")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.instance").value(RUTA));

        verify(noches, never()).quitarEquipo(any());
    }

    /** Cuando sale el 202, la reserva ya está reasignada: A.3 pide procesar antes de responder. */
    @Test
    void conEquivalenteResponde202YLaReservaYaEstaReasignada() throws Exception {
        Long id = guardada();

        avisar("SERVICIO").andExpect(status().isAccepted());

        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(leida(id).getUltimoAviso().mensaje()).contains("Dobson 200 mm B");
    }

    @Test
    void sinEquivalenteResponde202YLaReservaYaEstaCancelada() throws Exception {
        Long id = guardada();
        when(equipamiento.buscarOperativos(any(), any())).thenReturn(List.of());

        avisar("SERVICIO").andExpect(status().isAccepted());

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(leida(id).getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
    }

    /** Decisión 0018, punto 10: pendiente no es un fallo, lo retoma la reevaluación. */
    @Test
    void siMsSociosNoRespondeResponde202YLaReservaQuedaPendiente() throws Exception {
        Long id = guardada();
        when(socios.consultarElegibilidad(any(), any()))
                .thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", null));

        avisar("SERVICIO").andExpect(status().isAccepted());

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(leida(id).getEquipoId()).isEqualTo(ROTO);
    }

    /** A.3: recibir dos veces el mismo evento no rompe nada. */
    @Test
    void repetirElEventoResponde202YNoCambiaNada() throws Exception {
        Long id = guardada();

        avisar("SERVICIO").andExpect(status().isAccepted());
        avisar("SERVICIO").andExpect(status().isAccepted());

        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Punto 9: 5xx para que ms-equipamiento reintente, y lo ya procesado queda guardado. */
    @Test
    void siFallaQuitarEquipoResponde500YLaReservaQuedaGuardada() throws Exception {
        Long id = guardada();
        doThrow(new IllegalStateException("falla simulada de quitarEquipo")).when(noches).quitarEquipo(ROTO);

        avisar("SERVICIO")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));

        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
    }

    @Test
    void conUnTokenDeSocioResponde403YNoCambiaNada() throws Exception {
        Long id = guardada();

        avisar("SOCIO").andExpect(status().isForbidden());

        assertThat(leida(id).getEquipoId()).isEqualTo(ROTO);
        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    @Test
    void swaggerMuestraElEndpointConSuCuerpo() throws Exception {
        String ruta = "$.paths['" + RUTA + "'].post";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(ruta).exists())
                .andExpect(jsonPath(ruta + ".requestBody").exists())
                .andExpect(jsonPath(ruta + ".parameters").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.EventoEquipoPedido.properties.equipoId").exists());
    }
}

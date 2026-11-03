package ar.edu.utn.frc.club.observaciones.reasignacion;

import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.AHORA;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_A_ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.enEstado;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * TEMPORAL: sin el perfil fake, como en el compose, mientras SociosClient, NocheConsultas y NochePublicaService no
 * tienen implementación real (decisión 0018, punto 3). Prueba lo que hoy pasa, no lo que tiene que pasar. A lo borra
 * en el MR en que integra el último de los tres. EquipamientoClient es un mock para no depender de otro servicio.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@Import({ PostgresDePrueba.class, EventoSinBeansDeATest.RelojFijo.class })
class EventoSinBeansDeATest {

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

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
    }

    /** Falta NocheConsultas: pendiente, sin reasignar ni cancelar. Falta NochePublicaService: 500, y ms-equipamiento reintenta. */
    @Test
    void laReservaQuedaPendienteYElEventoResponde500() throws Exception {
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_ROTO);
        when(equipamiento.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO)).thenReturn(List.of(DOBSON_B));
        Long id = repositorio.save(enEstado(EstadoReserva.CONFIRMADA)).getId();

        mvc.perform(post("/internal/eventos/equipos-no-operativos")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SERVICIO")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10", "equipoId": 3,
                                  "estadoNuevo": "FUERA_DE_SERVICIO", "motivo": "DANIO", "ocurridoEn": "2026-10-30T23:40:00Z" }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));

        Reserva reserva = repositorio.findById(id).orElseThrow();
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
        assertThat(reserva.getEstadoAnterior()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getUltimoAviso()).isNull();
    }
}

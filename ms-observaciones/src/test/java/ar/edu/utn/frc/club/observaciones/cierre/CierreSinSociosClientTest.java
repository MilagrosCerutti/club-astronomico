package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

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
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * TEMPORAL: sin el perfil fake, como en el compose, mientras SociosClient no tiene implementación real (decisión 0015,
 * punto 4). Prueba lo que hoy pasa, no lo que tiene que pasar. A borra el test del 500 en el MR en que integra el real
 * y quita el @Lazy de CierreSesionService. EquipamientoClient es un mock para no depender de otro servicio.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@Import({ PostgresDePrueba.class, CierreSinSociosClientTest.RelojFijo.class })
class CierreSinSociosClientTest {

    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final FranjaHoraria TURNO = new FranjaHoraria(INICIO, INICIO.plus(Duration.ofHours(2)));
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(TURNO.fin().plus(Duration.ofHours(1)), ZoneOffset.UTC);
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

    private Long guardada() {
        return repositorio.save(CierreDePrueba.enEstado(EstadoReserva.CONFIRMADA, TURNO)).getId();
    }

    private ResultActions cerrarComoInstructor(Long id, String cuerpo) throws Exception {
        return mvc.perform(post("/api/reservas/{id}/cierre", id)
                .with(jwt().jwt(j -> j.subject(INSTRUCTOR)).authorities(new SimpleGrantedAuthority("ROLE_INSTRUCTOR")))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** 500 y no 503: no es que ms-socios no responda, es que todavía no hay cliente. No se guarda nada. */
    @Test
    void conAsistioFalseEs500HastaQueAIntegreSociosClientYNoGuardaNada() throws Exception {
        Long id = guardada();

        cerrarComoInstructor(id, "{ \"asistio\": false }")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"));

        Reserva reserva = repositorio.findById(id).orElseThrow();
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAsistio()).isNull();
    }

    /** No llama a ms-socios, así que no le afecta que falte el cliente. */
    @Test
    void conAsistioTrueFunciona() throws Exception {
        Long id = guardada();

        cerrarComoInstructor(id, "{ \"asistio\": true, \"horasUso\": 1.5 }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"));

        verify(equipamiento).registrarHoras(CierreDePrueba.EQUIPO, id, 1.5);
    }
}

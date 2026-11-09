package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.ConnectException;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosHttp;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * El cierre de sesión sin el perfil fake, como en el compose: SociosClient es el real (SociosClientImpl), y el pedido
 * pasa por el controller, CierreSesionService y PostgreSQL. Solo se simulan los bordes de red: EquipamientoClient y
 * SociosHttp, el bean que hace las llamadas a ms-socios. Al simular SociosHttp no hay reintentos ni circuito (las
 * anotaciones están en el bean real): cada test ve la excepción que queda después de los reintentos, y SociosClientImpl
 * la traduce como en producción (decisión 0006, punto 5). CierreSesionPersistenciaTest prueba el mismo 404 con
 * FakeSociosClient; acá se prueba con la traducción real (decisión 0015, punto 7).
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@Import({ PostgresDePrueba.class, CierreConSociosClientRealTest.RelojFijo.class })
class CierreConSociosClientRealTest {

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

    @MockitoBean
    private SociosHttp sociosHttp;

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

    /** Lo que había antes del cierre: si algo falla, en la base no cambió nada (decisión 0015, punto 6). */
    private void quedoComoEstaba(Long id) {
        Reserva reserva = repositorio.findById(id).orElseThrow();
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAsistio()).isNull();
    }

    /** ms-socios responde 404: SociosClientImpl lanza SocioNoEncontradoException y el cierre no la traduce (0015, punto 7). */
    @Test
    void conAsistioFalseYSocioInexistenteEs404YNoGuardaNada() throws Exception {
        Long id = guardada();
        doThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, new byte[0], null))
                .when(sociosHttp).registrarInasistencia(any(), any(), any(), any());

        cerrarComoInstructor(id, "{ \"asistio\": false }")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"));

        verify(sociosHttp).registrarInasistencia(CierreDePrueba.SOCIO_PLENO, id, INICIO, MotivoInasistencia.NO_ASISTIO);
        quedoComoEstaba(id);
    }

    /** ms-socios no responde (lo que queda después de los 4 intentos): 503 y la reserva queda como estaba (dominio §8). */
    @Test
    void conAsistioFalseYMsSociosCaidoEs503YNoGuardaNada() throws Exception {
        Long id = guardada();
        doThrow(new ResourceAccessException("I/O error on POST request", new ConnectException("Connection refused")))
                .when(sociosHttp).registrarInasistencia(any(), any(), any(), any());

        cerrarComoInstructor(id, "{ \"asistio\": false }")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));

        verify(sociosHttp).registrarInasistencia(CierreDePrueba.SOCIO_PLENO, id, INICIO, MotivoInasistencia.NO_ASISTIO);
        quedoComoEstaba(id);
    }

    /** No llama a ms-socios. */
    @Test
    void conAsistioTrueFunciona() throws Exception {
        Long id = guardada();

        cerrarComoInstructor(id, "{ \"asistio\": true, \"horasUso\": 1.5 }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"));

        verify(equipamiento).registrarHoras(CierreDePrueba.EQUIPO, id, 1.5);
        verifyNoInteractions(sociosHttp);
    }
}

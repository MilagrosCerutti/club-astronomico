package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * El endpoint de punta a punta dentro del servicio: HTTP, seguridad, servicio, fakes de los clientes y PostgreSQL. El
 * JWT lo arma spring-security-test. Lo que no se prueba acá: los clientes reales y el Gateway (colección E2E, plan 8.2).
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, CierreFlujoTest.RelojFijo.class })
class CierreFlujoTest {

    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final FranjaHoraria TURNO = new FranjaHoraria(INICIO, INICIO.plus(Duration.ofHours(2)));
    private static final Instant AHORA = TURNO.fin().plus(Duration.ofHours(1));
    private static final String DUENIO = CierreDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String ASISTIO = "{ \"asistio\": true, \"horasUso\": 1.5 }";
    private static final String NO_ASISTIO = "{ \"asistio\": false }";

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

    @MockitoSpyBean
    private EquipamientoClient equipamiento;

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
        reset(equipamiento);
    }

    private Long guardada(EstadoReserva estado, FranjaHoraria turno, String socioId) {
        return repositorio.save(CierreDePrueba.enEstado(estado, turno, socioId)).getId();
    }

    private Long guardada(EstadoReserva estado) {
        return guardada(estado, TURNO, DUENIO);
    }

    private ResultActions cerrar(Long id, String sub, String rol, String cuerpo) throws Exception {
        return mvc.perform(post("/api/reservas/{id}/cierre", id)
                .with(jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_" + rol)))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    private void comoEstaba(Long id) {
        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(leida(id).getAsistio()).isNull();
        assertThat(leida(id).getHorasUso()).isNull();
    }

    /**
     * Decisión 0020, punto 6: el cierre guarda después de las llamadas remotas. Si mientras espera a ms-equipamiento otro
     * cambio guarda la misma reserva, @Version rechaza el guardado del cierre y ConcurrenciaAdvice (D) responde 409. El
     * otro cambio es real: se guarda en PostgreSQL desde la llamada simulada a registrarHoras, y sube la versión.
     */
    @Test
    void siOtroCambioGuardaLaReservaMientrasSeCierraEs409YQuedaElOtroCambio() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        doAnswer(llamada -> {
            Reserva otraCopia = leida(id);
            otraCopia.registrarAviso(new Aviso("Otro cambio mientras se cerraba", AHORA));
            repositorio.save(otraCopia);
            return null;
        }).when(equipamiento).registrarHoras(any(), any(), anyDouble());

        cerrar(id, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"))
                .andExpect(jsonPath("$.instance").value("/api/reservas/" + id + "/cierre"));

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(leida(id).getAsistio()).isNull();
        assertThat(leida(id).getUltimoAviso().mensaje()).isEqualTo("Otro cambio mientras se cerraba");
    }

    @Test
    void elSocioDuenioCierraYRecibeElReservaDTO() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        cerrar(id, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.asistio").value(true))
                .andExpect(jsonPath("$.horasUso").value(1.5))
                .andExpect(jsonPath("$.cierreAutomatico").value(false))
                .andExpect(jsonPath("$.advertencias[0]").value("RIESGO_ROCIO"));

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    @Test
    void elInstructorCierraConAsistioFalseSinHoras() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        cerrar(id, INSTRUCTOR, "INSTRUCTOR", NO_ASISTIO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FINALIZADA"))
                .andExpect(jsonPath("$.asistio").value(false))
                .andExpect(jsonPath("$.horasUso").isEmpty());
    }

    @Test
    void elSocioConAsistioFalseRecibe403YQuedaComoEstaba() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        cerrar(id, DUENIO, "SOCIO", NO_ASISTIO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));

        comoEstaba(id);
    }

    @Test
    void unSocioAjenoRecibe403YQuedaComoEstaba() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        cerrar(id, OTRO_SOCIO, "SOCIO", ASISTIO)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));

        comoEstaba(id);
    }

    @Test
    void unaReservaQueNoExisteEs404() throws Exception {
        cerrar(999_999L, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RESERVA_NO_ENCONTRADA"));
    }

    @Test
    void masHorasQueElTurnoEs400SobreHorasUso() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        cerrar(id, DUENIO, "SOCIO", "{ \"asistio\": true, \"horasUso\": 2.5 }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("horasUso"));

        comoEstaba(id);
    }

    /** §11: REACOMODO_PENDIENTE no se cierra. El ProblemDetail real, con el código del State. */
    @Test
    void unaReacomodoPendienteEs409() throws Exception {
        Long id = guardada(EstadoReserva.REACOMODO_PENDIENTE);

        cerrar(id, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
    }

    /** El turno empieza después de AHORA. */
    @Test
    void antesDelInicioEs422ConLaRegla() throws Exception {
        FranjaHoraria futuro = new FranjaHoraria(AHORA.plus(Duration.ofHours(1)), AHORA.plus(Duration.ofHours(3)));
        Long id = guardada(EstadoReserva.CONFIRMADA, futuro, DUENIO);

        cerrar(id, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R15_FUERA_DE_PLAZO"))
                .andExpect(jsonPath("$.regla").value("R15"));

        comoEstaba(id);
    }

    @Test
    void siMsEquipamientoNoRespondeEs503YQuedaComoEstaba() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null))
                .when(equipamiento).registrarHoras(any(), any(), anyDouble());

        cerrar(id, DUENIO, "SOCIO", ASISTIO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));

        comoEstaba(id);
    }

    /** Decisión 0015, punto 7, con la excepción y el fake reales: un sub que no es de la sección 2.8 del plan. */
    @Test
    void siMsSociosResponde404SeResponde404SinTraducirYQuedaComoEstaba() throws Exception {
        Long id = guardada(EstadoReserva.CONFIRMADA, TURNO, "99999999-9999-9999-9999-999999999999");

        cerrar(id, INSTRUCTOR, "INSTRUCTOR", NO_ASISTIO)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.regla").doesNotExist());

        comoEstaba(id);
    }

    /** Muestra el cuerpo y el id, sin el JWT como parámetro ni lo que el pedido no acepta. */
    @Test
    void swaggerMuestraElEndpointConSuCuerpo() throws Exception {
        String ruta = "$.paths['/api/reservas/{id}/cierre'].post";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(ruta).exists())
                .andExpect(jsonPath(ruta + ".parameters.length()").value(1))
                .andExpect(jsonPath(ruta + ".parameters[0].name").value("id"))
                .andExpect(jsonPath(ruta + ".requestBody").exists())
                .andExpect(jsonPath("$.components.schemas.CierrePedido.properties.asistio").exists())
                .andExpect(jsonPath("$.components.schemas.CierrePedido.properties.horasUso").exists())
                .andExpect(jsonPath("$.components.schemas.CierrePedido.properties.danio").exists())
                .andExpect(jsonPath("$.components.schemas.CierrePedido.properties.horasUsoValidas").doesNotExist());
    }
}

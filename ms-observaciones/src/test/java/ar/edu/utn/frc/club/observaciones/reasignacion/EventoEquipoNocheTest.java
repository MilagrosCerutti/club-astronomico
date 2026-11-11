package ar.edu.utn.frc.club.observaciones.reasignacion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaRepository;

/**
 * El evento de punta a punta dentro del servicio, hasta el quitarEquipo real de A (R20; decisión 0028) y PostgreSQL.
 * Los otros tests del endpoint lo simulan (documento 12 de A, sección 17). Sin el perfil fake, porque con ese perfil
 * NochePublicaService es FakeNochePublicaService (0028, punto 13); por eso se simula solo EquipamientoClient.
 * La noche se crea y se lee por la API de A (A.5), así el test depende de su contrato y no de cómo la guarda. El
 * repositorio se usa solo para borrar lo creado: el contexto y la base se comparten con otras clases.
 * Las inscripciones y la lista de espera son de A y las prueban sus tests (NochePublicaServiceQuitarEquipoTest).
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@Import({ PostgresDePrueba.class, EventoEquipoNocheTest.RelojFijo.class })
class EventoEquipoNocheTest {

    /** 72 h antes de la noche: R18 pide 48 h o más. */
    private static final Instant AHORA = Instant.parse("2026-11-17T00:00:00Z");
    private static final long ROTO = 3L;
    private static final long OTRO = 4L;
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String INSTRUCTOR_2 = "88888888-8888-8888-8888-888888888888";
    private static final String EVENTO = """
            { "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10", "equipoId": 3, "estadoNuevo": "FUERA_DE_SERVICIO",
              "motivo": "DANIO", "ocurridoEn": "2026-11-16T23:40:00Z" }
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
    private NochePublicaRepository noches;

    @MockitoBean
    private EquipamientoClient equipamiento;

    /** Al crear la noche, los dos equipos están operativos (R18). */
    @BeforeEach
    void losEquiposEstanOperativos() {
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(equipo(ROTO, EstadoEquipo.OPERATIVO));
        when(equipamiento.obtenerEquipo(OTRO)).thenReturn(equipo(OTRO, EstadoEquipo.OPERATIVO));
    }

    @AfterEach
    void limpiar() {
        noches.deleteAll();
    }

    private static Equipo equipo(long id, EstadoEquipo estado) {
        return ReasignacionDePrueba.equipo(id, "Dobson " + id, estado);
    }

    /** POST /api/noches del 20/11 de 00:00 a 03:00 UTC, con el cupo del perfil por defecto (8 por equipo). */
    private Long nocheCon(String equipos) throws Exception {
        String pedido = """
                { "inicio": "2026-11-20T00:00:00Z", "fin": "2026-11-20T03:00:00Z", "equipos": [ %s ] }
                """.formatted(equipos);
        String cuerpo = mvc.perform(post("/api/noches")
                        .with(jwt().jwt(j -> j.subject(INSTRUCTOR)).authorities(new SimpleGrantedAuthority("ROLE_INSTRUCTOR")))
                        .contentType(MediaType.APPLICATION_JSON).content(pedido))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.<Number>read(cuerpo, "$.id").longValue();
    }

    private static String asignado(long equipoId, String instructor) {
        return """
                { "equipoId": %d, "instructorSub": "%s", "instructorNombre": "Instructor" }""".formatted(equipoId, instructor);
    }

    private ResultActions avisar() throws Exception {
        return mvc.perform(post("/internal/eventos/equipos-no-operativos")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SERVICIO")))
                .contentType(MediaType.APPLICATION_JSON).content(EVENTO));
    }

    private ResultActions consultar(Long id) throws Exception {
        return mvc.perform(get("/api/noches/{id}", id).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VISITANTE"))));
    }

    /** R20 con dos equipos: la noche pierde el roto y el cupo baja lo que aportaba (0024, punto 10). */
    @Test
    void conDosEquiposLaNocheSigueProgramadaConLaMitadDelCupo() throws Exception {
        Long id = nocheCon(asignado(ROTO, INSTRUCTOR) + ", " + asignado(OTRO, INSTRUCTOR_2));
        consultar(id).andExpect(jsonPath("$.cupo").value(16));
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(equipo(ROTO, EstadoEquipo.FUERA_DE_SERVICIO));

        avisar().andExpect(status().isAccepted());

        consultar(id)
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(8))
                .andExpect(jsonPath("$.equipos.length()").value(1))
                .andExpect(jsonPath("$.equipos[0].equipoId").value(OTRO));
    }

    /** R20 con el último equipo: CHARLA, el equipo queda registrado y el cupo no baja (Anexo C.7). */
    @Test
    void conElUltimoEquipoLaNochePasaACharla() throws Exception {
        Long id = nocheCon(asignado(ROTO, INSTRUCTOR));
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(equipo(ROTO, EstadoEquipo.FUERA_DE_SERVICIO));

        avisar().andExpect(status().isAccepted());

        consultar(id)
                .andExpect(jsonPath("$.estado").value("CHARLA"))
                .andExpect(jsonPath("$.cupo").value(8))
                .andExpect(jsonPath("$.equipos.length()").value(1))
                .andExpect(jsonPath("$.equipos[0].equipoId").value(ROTO));
    }

    /** Decisión 0029: el evento llega cuando el equipo ya está reparado. 202, y la noche no pierde nada. */
    @Test
    void unEventoAtrasadoDeUnEquipoReparadoNoCambiaLaNoche() throws Exception {
        Long id = nocheCon(asignado(ROTO, INSTRUCTOR));

        avisar().andExpect(status().isAccepted());

        consultar(id)
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(8))
                .andExpect(jsonPath("$.equipos[0].equipoId").value(ROTO));
    }

    /** Decisión 0029: sin el estado del equipo no se quita (no tiene vuelta atrás). No es 2xx: ms-equipamiento reintenta. */
    @Test
    void siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega() throws Exception {
        Long id = nocheCon(asignado(ROTO, INSTRUCTOR));
        when(equipamiento.obtenerEquipo(any()))
                .thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));

        avisar()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));

        consultar(id)
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(8));
    }
}

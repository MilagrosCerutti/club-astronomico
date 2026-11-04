package ar.edu.utn.frc.club.socios.socio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.habilitacion.Habilitacion;
import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionRepository;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.inasistencia.Inasistencia;
import ar.edu.utn.frc.club.socios.inasistencia.InasistenciaRepository;
import ar.edu.utn.frc.club.socios.inasistencia.MotivoInasistencia;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
import ar.edu.utn.frc.club.socios.suspension.SuspensionRepository;

/**
 * Inasistencias, suspensiones y habilitaciones de un socio, por HTTP y contra PostgreSQL (decisión 0023, puntos 1 y
 * 4). Prueba lo que no ve el test con el repositorio simulado: el ORDER BY id de la base y que suspensionId sale de la
 * relación LAZY dentro de la transacción. Se consulta con INSTRUCTOR, el rol que suma la 0023.
 * Para que el ORDER BY se note, a la primera fila de cada tabla se le hace un UPDATE: PostgreSQL escribe una versión
 * nueva de la fila al final de la tabla, así que sin ORDER BY esa fila normalmente saldría última.
 * Misma configuración que ArranqueTest, así comparten el contexto y el contenedor; el @AfterEach borra solo las filas
 * de este socio, primero las que apuntan a otras.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class ConsultasDeSocioIntegracionTest {

    private static final String SOCIO = "0123abcd-0000-0000-0000-000000000001";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private InasistenciaRepository inasistencias;

    @Autowired
    private SuspensionRepository suspensiones;

    @Autowired
    private HabilitacionRepository habilitaciones;

    @Autowired
    private JdbcTemplate jdbc;

    private Socio socio;

    @BeforeEach
    void crearSocio() {
        socio = socios.save(new Socio(SOCIO, "Socio de prueba", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true));
    }

    @AfterEach
    void borrarLasFilasDeEsteSocio() {
        jdbc.update("DELETE FROM inasistencia WHERE socio_id = ?", SOCIO);
        jdbc.update("DELETE FROM suspension WHERE socio_id = ?", SOCIO);
        jdbc.update("DELETE FROM habilitacion WHERE socio_id = ?", SOCIO);
        jdbc.update("DELETE FROM socio WHERE id = ?", SOCIO);
    }

    @Test
    void lasInasistenciasSalenPorIdConLaSuspensionQueGeneraronONull() throws Exception {
        Suspension suspension = suspensiones.save(new Suspension(socio,
                Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-12-15T02:00:00Z")));
        // Fechas al revés del id: el orden de la respuesta es por id, no por fecha
        Long primera = inasistencias.save(new Inasistencia(socio, 901L, Instant.parse("2026-11-15T02:00:00Z"),
                MotivoInasistencia.NO_ASISTIO, 3)).getId();
        Long segunda = inasistencias.save(new Inasistencia(socio, 902L, Instant.parse("2026-10-01T02:00:00Z"),
                MotivoInasistencia.CANCELACION_TARDIA, 1)).getId();
        // La primera generó la suspensión: el UPDATE además la manda al final de la tabla
        jdbc.update("UPDATE inasistencia SET suspension_id = ? WHERE id = ?", suspension.getId(), primera);

        mvc.perform(get("/api/socios/{id}/inasistencias", SOCIO).with(Tokens.instructor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(primera))
                .andExpect(jsonPath("$[0].reservaId").value(901))
                .andExpect(jsonPath("$[0].inasistenciasEnVentana").value(3))
                .andExpect(jsonPath("$[0].suspensionId").value(suspension.getId()))
                .andExpect(jsonPath("$[1].id").value(segunda))
                .andExpect(jsonPath("$[1].motivo").value("CANCELACION_TARDIA"))
                .andExpect(jsonPath("$[1].suspensionId").value(org.hamcrest.Matchers.nullValue()));
    }

    /** Con el reloj real: una ya vencida y otra que va de 2020 a 2099. */
    @Test
    void lasSuspensionesSalenPorIdConSuVigencia() throws Exception {
        Long vencida = suspensiones.save(new Suspension(socio,
                Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2020-01-31T00:00:00Z"))).getId();
        Long vigente = suspensiones.save(new Suspension(socio,
                Instant.parse("2020-02-01T00:00:00Z"), Instant.parse("2099-01-01T00:00:00Z"))).getId();
        jdbc.update("UPDATE suspension SET hasta = hasta WHERE id = ?", vencida);

        mvc.perform(get("/api/socios/{id}/suspensiones", SOCIO).with(Tokens.instructor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(vencida))
                .andExpect(jsonPath("$[0].vigente").value(false))
                .andExpect(jsonPath("$[1].id").value(vigente))
                .andExpect(jsonPath("$[1].vigente").value(true));
    }

    @Test
    void lasHabilitacionesSalenPorIdConElIdDelSocio() throws Exception {
        Long basica = habilitaciones.save(new Habilitacion(socio, TipoHabilitacion.BASICA,
                Instant.parse("2026-06-10T15:00:00Z"))).getId();
        Long avanzada = habilitaciones.save(new Habilitacion(socio, TipoHabilitacion.AVANZADA,
                Instant.parse("2026-01-10T15:00:00Z"))).getId();
        jdbc.update("UPDATE habilitacion SET fecha = fecha WHERE id = ?", basica);

        mvc.perform(get("/api/socios/{id}/habilitaciones", SOCIO).with(Tokens.socio(SOCIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(basica))
                .andExpect(jsonPath("$[0].socioId").value(SOCIO))
                .andExpect(jsonPath("$[0].tipo").value("BASICA"))
                .andExpect(jsonPath("$[1].id").value(avanzada))
                .andExpect(jsonPath("$[1].tipo").value("AVANZADA"));
    }

    /** Un socio sin nada responde listas vacías, no 404. */
    @Test
    void unSocioSinRegistrosRespondeListasVacias() throws Exception {
        for (String subrecurso : new String[] {"inasistencias", "suspensiones", "habilitaciones"}) {
            mvc.perform(get("/api/socios/{id}/" + subrecurso, SOCIO).with(Tokens.comision()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }
}

package ar.edu.utn.frc.club.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import ar.edu.utn.frc.club.socios.habilitacion.Habilitacion;
import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionRepository;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Criterio de aceptación del plan (tabla de A en la sección 3): la elegibilidad responde bien para los socios de
 * prueba, con los datos reales del data.sql y la aplicación completa. Es el único test que carga data.sql: lo
 * vuelve a activar sobre el never de src/test/resources/application.properties, con el mismo mecanismo que el compose.
 * Los ejemplos del contrato de socios que coinciden con estos datos se nombran en cada test.
 */
@SpringBootTest(properties = "spring.sql.init.mode=always")
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class DatosDePruebaTest {

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String SUSPENDIDO = "55555555-5555-5555-5555-555555555555";
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";

    /**
     * El reloj del test va 1 hora adelante. La suspensión se carga con el now() de PostgreSQL, que corre en la VM de
     * Docker: si ese reloj va unos segundos adelante del de Windows, desde quedaría en el futuro y el test fallaría a
     * veces. En el compose no pasa, porque ms-socios y postgres comparten la VM. Una hora no cambia nada más: la
     * suspensión dura 30 días.
     */
    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.offset(Clock.systemUTC(), Duration.ofHours(1));
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private HabilitacionRepository habilitaciones;

    private ResultActions elegibilidad(String sub, String habilitacion) throws Exception {
        var pedido = get("/internal/socios/{sub}/elegibilidad", sub).with(Tokens.servicio());
        return mvc.perform(habilitacion == null ? pedido : pedido.param("habilitacion", habilitacion));
    }

    private void esperarJson(String sub, String habilitacion, String esperado) throws Exception {
        String cuerpo = elegibilidad(sub, habilitacion).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JSONAssert.assertEquals(esperado, cuerpo, true);
    }

    private Map<String, Object> suspensionCargada() {
        return jdbc.queryForMap("SELECT desde, hasta FROM suspension WHERE id = 1");
    }

    private static Instant instante(Object columna) {
        return ((Timestamp) columna).toInstant();
    }

    // Los seis socios

    /** Ejemplo elegibilidad-inicial-basica. */
    @Test
    void socioInicial() throws Exception {
        esperarJson(INICIAL, "BASICA", """
                { "socioId": "11111111-1111-1111-1111-111111111111", "activo": true, "cuotaAlDia": true,
                  "suspendidoHasta": null, "habilitado": true, "categoria": "INICIAL", "cupoSemanal": 1 }
                """);
    }

    /** Ejemplo elegibilidad-pleno. */
    @Test
    void socioPleno() throws Exception {
        esperarJson(PLENO, null, """
                { "socioId": "22222222-2222-2222-2222-222222222222", "activo": true, "cuotaAlDia": true,
                  "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }
                """);
    }

    /** Ejemplo elegibilidad-pleno-avanzada: tiene BASICA, no alcanza para AVANZADA. */
    @Test
    void socioPlenoConAvanzadaNoEstaHabilitado() throws Exception {
        esperarJson(PLENO, "AVANZADA", """
                { "socioId": "22222222-2222-2222-2222-222222222222", "activo": true, "cuotaAlDia": true,
                  "suspendidoHasta": null, "habilitado": false, "categoria": "PLENO", "cupoSemanal": 2 }
                """);
    }

    /** Ejemplo elegibilidad-investigador-avanzada. */
    @Test
    void socioInvestigador() throws Exception {
        esperarJson(INVESTIGADOR, "AVANZADA", """
                { "socioId": "33333333-3333-3333-3333-333333333333", "activo": true, "cuotaAlDia": true,
                  "suspendidoHasta": null, "habilitado": true, "categoria": "INVESTIGADOR", "cupoSemanal": 4 }
                """);
    }

    /** Ejemplo elegibilidad-moroso. */
    @Test
    void socioMoroso() throws Exception {
        esperarJson(MOROSO, null, """
                { "socioId": "44444444-4444-4444-4444-444444444444", "activo": true, "cuotaAlDia": false,
                  "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }
                """);
    }

    /**
     * Ejemplo elegibilidad-suspendido, con las fechas que puso data.sql: suspendidoHasta es exactamente la hasta de la
     * base, y la suspensión dura 30 días.
     */
    @Test
    void socioSuspendido() throws Exception {
        Instant desde = instante(suspensionCargada().get("desde"));
        Instant hasta = instante(suspensionCargada().get("hasta"));

        String cuerpo = elegibilidad(SUSPENDIDO, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.cuotaAlDia").value(true))
                .andExpect(jsonPath("$.habilitado").value(true))
                .andExpect(jsonPath("$.categoria").value("PLENO"))
                .andExpect(jsonPath("$.cupoSemanal").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String suspendidoHasta = JsonPath.read(cuerpo, "$.suspendidoHasta");
        assertThat(Instant.parse(suspendidoHasta)).isEqualTo(hasta);
        assertThat(Duration.between(desde, hasta)).isEqualTo(Duration.ofDays(30));
    }

    /** Ejemplo elegibilidad-inactivo: 200 con activo false, no 404. */
    @Test
    void socioInactivo() throws Exception {
        esperarJson(INACTIVO, null, """
                { "socioId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "activo": false, "cuotaAlDia": true,
                  "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }
                """);
    }

    /** Ejemplo error-elegibilidad-no-socio: el instructor tiene cuenta, pero no es socio. */
    @Test
    void elInstructorNoEsSocio() throws Exception {
        elegibilidad(Tokens.INSTRUCTOR, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"));
    }

    // Cómo se cargan

    @Test
    void cargaSeisSociosYUnaSuspension() {
        assertThat(socios.count()).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM suspension", Long.class)).isEqualTo(1);
    }

    /**
     * Un reinicio del contenedor vuelve a ejecutar data.sql: no tiene que duplicar filas ni pisar las que ya están.
     * Si pisara la suspensión, sus fechas cambiarían, porque now() ya es otro.
     */
    @Test
    void volverAEjecutarElDataSqlNoDuplicaNiPisaNada() throws Exception {
        long sociosAntes = socios.count();
        long habilitacionesAntes = habilitaciones.count();
        Map<String, Object> suspensionAntes = suspensionCargada();

        try (Connection conexion = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(conexion, new ClassPathResource("data.sql"));
        }

        assertThat(socios.count()).isEqualTo(sociosAntes);
        assertThat(habilitaciones.count()).isEqualTo(habilitacionesAntes);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM suspension", Long.class)).isEqualTo(1);
        assertThat(suspensionCargada()).isEqualTo(suspensionAntes);
    }

    /**
     * Sin el setval de data.sql la secuencia empezaría en 1 y el alta chocaría con la habilitación 1 (plan 2.7).
     * @Transactional deshace el alta al terminar, así los demás tests ven los datos tal como los cargó data.sql.
     */
    @Test
    @Transactional
    void elPrimerAltaNoChocaConLosIdsDelDataSql() {
        Habilitacion nueva = habilitaciones.saveAndFlush(
                new Habilitacion(socios.getReferenceById(PLENO), TipoHabilitacion.BASICA, clock.instant()));

        assertThat(nueva.getId()).isGreaterThan(6L);
    }
}

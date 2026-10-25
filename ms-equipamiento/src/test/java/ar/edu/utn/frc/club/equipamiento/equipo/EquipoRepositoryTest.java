package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.EnumSet;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import ar.edu.utn.frc.club.equipamiento.PostgresDePrueba;

/** Contra PostgreSQL real (plan 2.1): data.sql usa ON CONFLICT y setval, que H2 no reproduce. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresDePrueba.class)
class EquipoRepositoryTest {

    private static final EnumSet<Aptitud> TODAS = EnumSet.allOf(Aptitud.class);

    @Autowired
    private EquipoRepository repositorio;

    @Autowired
    private DataSource dataSource;

    @Test
    void cargaLosCincoEquiposDelPlan28() {
        List<Equipo> equipos = repositorio.findAllByOrderByIdAsc();

        assertThat(equipos).extracting(Equipo::getId).containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(equipos).allSatisfy(e -> {
            assertThat(e.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
            assertThat(e.getHorasUso()).isZero();
        });
    }

    @Test
    void elTelescopioPrincipalTieneLosDatosDelPlan28() {
        Equipo principal = repositorio.findById(1L).orElseThrow();

        assertThat(principal.getNombre()).isEqualTo("Telescopio principal 300 mm");
        assertThat(principal.getTipo()).isEqualTo(TipoEquipo.TELESCOPIO);
        assertThat(principal.getAptitud()).isEqualTo(Aptitud.AMBAS);
        assertThat(principal.getHabilitacionRequerida()).isEqualTo(TipoHabilitacion.AVANZADA);
        assertThat(principal.getUmbralVientoKmh()).isEqualTo(25.0);
        assertThat(principal.getHorasMantenimiento()).isEqualTo(40.0);
    }

    @Test
    void laCamaraEsCieloProfundoConHabilitacionAvanzada() {
        Equipo camara = repositorio.findById(5L).orElseThrow();

        assertThat(camara.getTipo()).isEqualTo(TipoEquipo.CAMARA);
        assertThat(camara.getAptitud()).isEqualTo(Aptitud.CIELO_PROFUNDO);
        assertThat(camara.getHabilitacionRequerida()).isEqualTo(TipoHabilitacion.AVANZADA);
        assertThat(camara.getHorasMantenimiento()).isEqualTo(80.0);
    }

    @Test
    void telescopiosDeCieloProfundoOperativosIncluyenAlDeAptitudAmbas() {
        List<Equipo> candidatos = repositorio.buscar(
                TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO.compatibles(), EstadoEquipo.OPERATIVO);

        // C.4: para M42 los candidatos son el 1 (AMBAS), el 3 y el 4, en orden de id; la cámara (5) no es telescopio
        assertThat(candidatos).extracting(Equipo::getId).containsExactly(1L, 3L, 4L);
    }

    @Test
    void planetariaIncluyeAlDeAptitudAmbas() {
        assertThat(repositorio.buscar(null, Aptitud.PLANETARIA.compatibles(), null))
                .extracting(Equipo::getId).containsExactly(1L, 2L);
    }

    @Test
    void sinFiltrosDevuelveTodosOrdenadosPorId() {
        assertThat(repositorio.buscar(null, TODAS, null))
                .extracting(Equipo::getId).containsExactly(1L, 2L, 3L, 4L, 5L);
    }

    @Test
    void filtraPorTipo() {
        assertThat(repositorio.buscar(TipoEquipo.CAMARA, TODAS, null))
                .extracting(Equipo::getId).containsExactly(5L);
    }

    @Test
    void sinCoincidenciasDevuelveListaVacia() {
        assertThat(repositorio.buscar(null, TODAS, EstadoEquipo.FUERA_DE_SERVICIO)).isEmpty();
    }

    /**
     * Sin el setval de data.sql la secuencia empezaría en 1 y el alta chocaría con el equipo 1. Se pide
     * "mayor que 5" y no "igual a 6": otros tests comparten esta base y pueden haber avanzado la
     * secuencia, y el orden en que se ejecutan las clases cambia según la máquina.
     */
    @Test
    void elPrimerAltaNoChocaConLosIdsDelDataSql() {
        Equipo nuevo = repositorio.saveAndFlush(new Equipo("Refractor 102 mm", TipoEquipo.TELESCOPIO,
                Aptitud.PLANETARIA, TipoHabilitacion.BASICA, 30, 60));

        assertThat(nuevo.getId()).isGreaterThan(5L);
        assertThat(nuevo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
        assertThat(nuevo.getHorasUso()).isZero();
    }

    /** Un reinicio del contenedor vuelve a ejecutar data.sql: no tiene que duplicar ni borrar lo que cambió. */
    @Test
    void volverAEjecutarElDataSqlNoDuplicaNiPisaNada() throws Exception {
        Connection conexion = DataSourceUtils.getConnection(dataSource);
        try (Statement sentencia = conexion.createStatement()) {
            sentencia.executeUpdate("UPDATE equipo SET horas_uso = 12.5 WHERE id = 3");
        }

        ScriptUtils.executeSqlScript(conexion, new ClassPathResource("data.sql"));

        assertThat(repositorio.count()).isEqualTo(5);
        try (Statement sentencia = conexion.createStatement();
             ResultSet fila = sentencia.executeQuery("SELECT horas_uso FROM equipo WHERE id = 3")) {
            fila.next();
            assertThat(fila.getDouble(1)).isEqualTo(12.5);
        }
    }
}

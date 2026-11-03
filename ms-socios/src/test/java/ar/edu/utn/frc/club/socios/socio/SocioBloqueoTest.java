package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;

/**
 * Documento 05, 4.3: SocioRepository.buscarParaActualizar bloquea la fila del socio (SELECT ... FOR UPDATE) hasta que
 * termina la transacción, y ese bloqueo no frena las lecturas comunes, como las de la elegibilidad.
 * Sin hilos: mientras una transacción tiene el bloqueo, otra conexión, abierta aparte con JDBC, prueba qué puede hacer.
 * No comparte contexto con ArranqueTest (no tiene @AutoConfigureMockMvc), así que tiene su propio contenedor. Igual
 * borra el socio que crea: otro test con esta misma configuración compartiría la base.
 */
@SpringBootTest
@Import(PostgresDePrueba.class)
class SocioBloqueoTest {

    private static final String SUB = "22222222-2222-2222-2222-222222222222";
    /** "No se pudo obtener el bloqueo" (lock_not_available) en PostgreSQL. */
    private static final String SIN_BLOQUEO = "55P03";

    @Autowired
    private SocioRepository socios;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager administrador;

    /** Lo que se hace en la otra conexión. Puede lanzar SQLException, a diferencia de un Runnable. */
    private interface EnOtraConexion {
        void hacer(Connection otra) throws SQLException;
    }

    /**
     * dataSource.getConnection() pide una conexión nueva al pool: no es la de la transacción del test, que Spring
     * guarda aparte. Así se comporta como otro pedido que llega al mismo tiempo.
     */
    private void enOtraConexion(EnOtraConexion accion) {
        try (Connection otra = dataSource.getConnection()) {
            accion.hacer(otra);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Dentro de una transacción que bloqueó al socio, hace la acción en otra conexión. */
    private void conElSocioBloqueado(EnOtraConexion accion) {
        new TransactionTemplate(administrador).executeWithoutResult(estado -> {
            assertThat(socios.buscarParaActualizar(SUB)).isPresent();
            enOtraConexion(accion);
        });
    }

    private static void forUpdateNowait(Connection otra) throws SQLException {
        try (PreparedStatement consulta = otra.prepareStatement("SELECT id FROM socio WHERE id = ? FOR UPDATE NOWAIT")) {
            consulta.setString(1, SUB);
            consulta.executeQuery().close();
        }
    }

    /** Se confirma antes del test: la otra conexión solo ve lo confirmado. */
    @BeforeEach
    void guardarSocio() {
        socios.save(new Socio(SUB, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true));
    }

    @AfterEach
    void borrarSocio() {
        socios.deleteById(SUB);
    }

    /** Control: sin nadie que lo tenga, el FOR UPDATE NOWAIT de la otra conexión funciona. */
    @Test
    void sinUnaTransaccionQueLoBloqueeOtroForUpdateFunciona() {
        enOtraConexion(otra -> forUpdateNowait(otra));
    }

    /** NOWAIT falla en el acto en lugar de esperar: si falla, es porque la fila está bloqueada. */
    @Test
    void mientrasLaTransaccionTieneElBloqueoOtroForUpdateNoPuede() {
        conElSocioBloqueado(otra -> assertThatThrownBy(() -> forUpdateNowait(otra))
                .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(SIN_BLOQUEO)));
    }

    /**
     * Lo que hace la elegibilidad: un SELECT común. Con setQueryTimeout(2), si esperara el bloqueo, PostgreSQL lo
     * cancelaría a los 2 segundos y el test fallaría.
     */
    @Test
    void mientrasLaTransaccionTieneElBloqueoUnSelectComunNoEspera() {
        conElSocioBloqueado(otra -> {
            try (PreparedStatement consulta = otra.prepareStatement("SELECT nombre FROM socio WHERE id = ?")) {
                consulta.setQueryTimeout(2);
                consulta.setString(1, SUB);
                try (ResultSet fila = consulta.executeQuery()) {
                    assertThat(fila.next()).isTrue();
                    assertThat(fila.getString("nombre")).isEqualTo("Socio Pleno");
                }
            }
        });
    }
}

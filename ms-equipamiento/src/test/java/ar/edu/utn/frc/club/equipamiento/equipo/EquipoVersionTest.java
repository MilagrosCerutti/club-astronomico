package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.equipamiento.PostgresDePrueba;

/**
 * @Version contra PostgreSQL real. Sin la transacción del test (NOT_SUPPORTED): cada save confirma
 * por su cuenta, como dos pedidos distintos.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresDePrueba.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EquipoVersionTest {

    @Autowired
    private EquipoRepository repositorio;

    private Long id;

    @AfterEach
    void borrarElEquipoDePrueba() {
        if (id != null) {
            repositorio.deleteById(id);
        }
    }

    @Test
    void dosCierresQueLeyeronLaMismaVersionNoSePisan() {
        id = repositorio.save(new Equipo("Dobson de prueba", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20, 40)).getId();

        // Los dos pedidos leen el equipo con 0 h y la misma versión
        Equipo leidoPorElPrimero = repositorio.findById(id).orElseThrow();
        Equipo leidoPorElSegundo = repositorio.findById(id).orElseThrow();

        leidoPorElPrimero.registrarHoras(2);
        repositorio.save(leidoPorElPrimero);

        // El segundo suma sobre las 0 h que leyó: sin @Version guardaría 3 h y se perderían las 2 del primero
        leidoPorElSegundo.registrarHoras(3);
        assertThatThrownBy(() -> repositorio.save(leidoPorElSegundo))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(repositorio.findById(id).orElseThrow().getHorasUso()).isEqualTo(2.0);
    }

    @Test
    void reintentarDespuesDelConflictoSumaSobreLoQueYaHabia() {
        id = repositorio.save(new Equipo("Dobson de prueba", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20, 40)).getId();
        Equipo leidoPorElPrimero = repositorio.findById(id).orElseThrow();
        Equipo leidoPorElSegundo = repositorio.findById(id).orElseThrow();
        leidoPorElPrimero.registrarHoras(2);
        repositorio.save(leidoPorElPrimero);
        leidoPorElSegundo.registrarHoras(3);
        assertThatThrownBy(() -> repositorio.save(leidoPorElSegundo))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        // El reintento vuelve a leer: ahora ve 2 h y la versión nueva
        Equipo releido = repositorio.findById(id).orElseThrow();
        releido.registrarHoras(3);
        repositorio.save(releido);

        assertThat(repositorio.findById(id).orElseThrow().getHorasUso()).isEqualTo(5.0);
    }
}

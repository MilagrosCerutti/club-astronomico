package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * El bloqueo optimista de Reserva contra PostgreSQL real (decisión 0020, punto 1). El test no abre ninguna transacción:
 * cada llamada al repositorio confirma la suya, como dos pedidos distintos. Por eso cada test borra lo que guardó.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReservaVersionTest {

    @Autowired
    private ReservaRepository repositorio;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> guardadas = new ArrayList<>();

    @AfterEach
    void borrarLasGuardadas() {
        repositorio.deleteAllById(guardadas);
    }

    private Long guardada(Reserva reserva) {
        Long id = repositorio.save(reserva).getId();
        guardadas.add(id);
        return id;
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    @Test
    void unaReservaNuevaArrancaEnCeroYCadaGuardadoConCambiosSubeLaVersion() {
        Long id = guardada(ReservasDePrueba.nueva());
        assertThat(leida(id).getVersion()).isZero();

        Reserva copia = leida(id);
        copia.confirmar(ReservasDePrueba.factible());
        repositorio.save(copia);

        assertThat(leida(id).getVersion()).isEqualTo(1);
    }

    /** El caso de la decisión 0017: el socio cancela mientras la reevaluación evalúa. La reevaluación no lo pisa. */
    @Test
    void deDosCopiasDeLaMismaReservaLaSegundaEnGuardarFallaYNoPisaALaPrimera() {
        Long id = guardada(ReservasDePrueba.nueva());
        Reserva delSocio = leida(id);
        Reserva deLaReevaluacion = leida(id);

        delSocio.cancelar(MotivoCancelacion.SOCIO);
        repositorio.save(delSocio);
        deLaReevaluacion.confirmar(ReservasDePrueba.factible());

        assertThatThrownBy(() -> repositorio.save(deLaReevaluacion))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        Reserva enLaBase = leida(id);
        assertThat(enLaBase.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(enLaBase.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(enLaBase.getVersion()).isEqualTo(1);
    }

    /** Reintentar es seguro: el reintento relee y aplica sobre lo que hay. Acá el otro cambio era compatible. */
    @Test
    void despuesDelConflictoReleerYVolverAAplicarFunciona() {
        Long id = guardada(ReservasDePrueba.nueva());
        Reserva primera = leida(id);
        Reserva segunda = leida(id);
        primera.registrarEvaluacion(ReservasDePrueba.cieloSinVerificar());
        repositorio.save(primera);
        segunda.confirmar(ReservasDePrueba.factible());
        assertThatThrownBy(() -> repositorio.save(segunda)).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        Reserva releida = leida(id);
        releida.confirmar(ReservasDePrueba.factible());
        repositorio.save(releida);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(leida(id).getVersion()).isEqualTo(2);
    }

    /**
     * Una fila guardada antes de que existiera la columna, como las de un volumen de PostgreSQL que ya tenía reservas:
     * el INSERT no la nombra, así que toma el valor por defecto. Se lee con 0 y se puede cambiar (decisión 0020, punto 1).
     */
    @Test
    void unaFilaGuardadaSinLaColumnaDeVersionSeLeeConCeroYSePuedeCambiar() {
        Long id = jdbc.queryForObject("""
                insert into reserva (socio_id, categoria_socio, equipo_id, objeto_id, sitio_id, inicio, fin, estado,
                                     cierre_automatico, creada_en)
                values (?, 'PLENO', 3, 6, 1, ?, ?, 'CONDICIONAL', false, ?)
                returning id""", Long.class, ReservasDePrueba.SOCIO_PLENO,
                Timestamp.from(ReservasDePrueba.FRANJA.inicio()), Timestamp.from(ReservasDePrueba.FRANJA.fin()),
                Timestamp.from(ReservasDePrueba.AHORA));
        guardadas.add(id);

        Reserva vieja = leida(id);
        assertThat(vieja.getVersion()).isZero();
        vieja.cancelar(MotivoCancelacion.SOCIO);
        repositorio.save(vieja);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(leida(id).getVersion()).isEqualTo(1);
    }
}

package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;

/**
 * El listado de GET /api/reservas contra PostgreSQL real (plan 2.1 y 8.1; decisión 0014, punto 3).
 * Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class ReservaListadoRepositoryTest {

    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";

    @Autowired
    private ReservaRepository repositorio;

    @Autowired
    private TestEntityManager entidades;

    private Reserva guardada(EstadoReserva estado) {
        return repositorio.save(ReservasDePrueba.enEstado(estado));
    }

    private Reserva guardadaDeOtroSocio() {
        return repositorio.save(new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L,
                ReservasDePrueba.FRANJA, ReservasDePrueba.AHORA));
    }

    /**
     * Sin ORDER BY, PostgreSQL suele devolver al final la fila que se modificó, así que el orden de inserción no
     * alcanzaría para pasar el test. Modificar la primera lo hace más exigente.
     */
    private void modificarEnLaBase(Reserva reserva) {
        reserva.registrarAviso(new Aviso("Aviso de prueba", ReservasDePrueba.AHORA));
        entidades.flush();
        entidades.clear();
    }

    @Test
    void conSocioTraeSoloLasDeEseSocio() {
        Reserva propia = guardada(EstadoReserva.CONFIRMADA);
        guardadaDeOtroSocio();

        assertThat(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).extracting(Reserva::getId)
                .containsExactly(propia.getId());
    }

    /** A.5 no filtra por estado: el socio también ve las que ya terminaron. */
    @Test
    void conSocioTraeTodosLosEstados() {
        for (EstadoReserva estado : EstadoReserva.values()) {
            guardada(estado);
        }

        assertThat(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).extracting(Reserva::getEstado)
                .containsExactlyInAnyOrder(EstadoReserva.values());
    }

    @Test
    void conSocioOrdenaPorId() {
        Reserva primera = guardada(EstadoReserva.CONFIRMADA);
        Reserva segunda = guardada(EstadoReserva.CONFIRMADA);
        Reserva tercera = guardada(EstadoReserva.CONFIRMADA);
        Long[] esperados = { primera.getId(), segunda.getId(), tercera.getId() };
        modificarEnLaBase(primera);

        assertThat(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).extracting(Reserva::getId).containsExactly(esperados);
    }

    @Test
    void sinSocioTraeLasDeTodosOrdenadasPorId() {
        Reserva primera = guardada(EstadoReserva.CONFIRMADA);
        Reserva segunda = guardadaDeOtroSocio();
        Reserva tercera = guardada(EstadoReserva.CANCELADA);
        Long[] esperados = { primera.getId(), segunda.getId(), tercera.getId() };
        modificarEnLaBase(primera);

        assertThat(repositorio.findAllByOrderByIdAsc()).extracting(Reserva::getId).containsExactly(esperados);
    }

    @Test
    void sinReservasDevuelveListasVacias() {
        assertThat(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).isEmpty();
        assertThat(repositorio.findAllByOrderByIdAsc()).isEmpty();
    }
}

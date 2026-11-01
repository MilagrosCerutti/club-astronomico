package ar.edu.utn.frc.club.observaciones.reserva;

import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CANCELADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONDICIONAL;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONFIRMADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.FINALIZADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.REACOMODO_PENDIENTE;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;

/**
 * El conteo de R2 contra PostgreSQL real (plan 2.1 y 8.1). Cuenta en las semanas que calcula SemanaCupo:
 * el 16/11/2026 es lunes, y su 00:00 argentino es 03:00 UTC. Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class ReservaCupoRepositoryTest {

    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final Instant SEMANA_ANTERIOR = Instant.parse("2026-11-11T12:00:00Z");
    private static final Instant SEMANA_DEL_16 = Instant.parse("2026-11-18T12:00:00Z");

    @Autowired
    private ReservaRepository repositorio;

    private static FranjaHoraria franja(String inicio, String fin) {
        return new FranjaHoraria(Instant.parse(inicio), Instant.parse(fin));
    }

    /** Un turno de una hora, en la semana del 16/11, el día que se pida. */
    private static FranjaHoraria turnoDelDia(int dia) {
        return franja("2026-11-" + dia + "T12:00:00Z", "2026-11-" + dia + "T13:00:00Z");
    }

    private Reserva guardada(EstadoReserva estado, FranjaHoraria franja) {
        return repositorio.save(ReservasDePrueba.enEstado(estado, 3L, franja));
    }

    private long contar(Instant enLaSemanaDe, Long excluirReservaId) {
        FranjaHoraria semana = SemanaCupo.semanaQueContiene(enLaSemanaDe);
        return repositorio.contarDeSocioEnSemana(SOCIO, ReservaConsultasImpl.ACTIVAS, semana.inicio(), semana.fin(),
                excluirReservaId);
    }

    // --- Qué cuenta -----------------------------------------------------------------------------

    @Test
    void cuentaLasTresActivas() {
        guardada(CONFIRMADA, turnoDelDia(17));
        guardada(CONDICIONAL, turnoDelDia(18));
        guardada(REACOMODO_PENDIENTE, turnoDelDia(19));

        assertThat(contar(SEMANA_DEL_16, null)).isEqualTo(3);
    }

    @Test
    void noCuentaLasCanceladasNiLasFinalizadas() {
        guardada(CANCELADA, turnoDelDia(17));
        guardada(FINALIZADA, turnoDelDia(18));

        assertThat(contar(SEMANA_DEL_16, null)).isZero();
    }

    @Test
    void noCuentaLasReservasDeOtroSocio() {
        repositorio.save(new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L, turnoDelDia(17),
                ReservasDePrueba.AHORA));

        assertThat(contar(SEMANA_DEL_16, null)).isZero();
    }

    /** El cupo es del socio, no de cada equipo. */
    @Test
    void sumaLasReservasDeEquiposDistintos() {
        repositorio.save(ReservasDePrueba.enEstado(CONFIRMADA, 3L, turnoDelDia(17)));
        repositorio.save(ReservasDePrueba.enEstado(CONFIRMADA, 4L, turnoDelDia(18)));

        assertThat(contar(SEMANA_DEL_16, null)).isEqualTo(2);
    }

    // --- Bordes de la semana --------------------------------------------------------------------

    @Test
    void unaReservaQueEmpiezaElLunesALasCeroArgentinasCuentaEnEsaSemana() {
        guardada(CONFIRMADA, franja("2026-11-16T03:00:00Z", "2026-11-16T04:00:00Z"));

        assertThat(contar(SEMANA_DEL_16, null)).isEqualTo(1);
        assertThat(contar(SEMANA_ANTERIOR, null)).isZero();
    }

    /** 02:30 UTC del lunes es domingo a las 23:30 en Argentina. */
    @Test
    void unaReservaQueEmpiezaElDomingoALaNocheCuentaEnLaSemanaAnterior() {
        guardada(CONFIRMADA, franja("2026-11-16T02:30:00Z", "2026-11-16T03:00:00Z"));

        assertThat(contar(SEMANA_ANTERIOR, null)).isEqualTo(1);
        assertThat(contar(SEMANA_DEL_16, null)).isZero();
    }

    /** Decisión 0013, punto 7: de domingo a las 23:00 a lunes a la 01:00 argentinos, cuenta solo donde empieza. */
    @Test
    void unaReservaQueCruzaDeDomingoALunesCuentaSoloDondeEmpieza() {
        guardada(CONFIRMADA, franja("2026-11-16T02:00:00Z", "2026-11-16T04:00:00Z"));

        assertThat(contar(SEMANA_ANTERIOR, null)).isEqualTo(1);
        assertThat(contar(SEMANA_DEL_16, null)).isZero();
    }

    // --- excluirReservaId -----------------------------------------------------------------------

    /** R17: al modificar, R2 no cuenta a la reserva misma. */
    @Test
    void excluirUnaReservaNoLaCuentaYSiCuentaLasDemas() {
        Reserva propia = guardada(CONFIRMADA, turnoDelDia(17));
        guardada(CONFIRMADA, turnoDelDia(18));

        assertThat(contar(SEMANA_DEL_16, propia.getId())).isEqualTo(1);
    }

    /** En SQL "id <> null" nunca es verdadero: sin el "is null" de la consulta, al crear daría siempre 0. */
    @Test
    void sinReservaAExcluirCuentaTodas() {
        guardada(CONFIRMADA, turnoDelDia(17));
        guardada(CONFIRMADA, turnoDelDia(18));

        assertThat(contar(SEMANA_DEL_16, null)).isEqualTo(2);
    }
}

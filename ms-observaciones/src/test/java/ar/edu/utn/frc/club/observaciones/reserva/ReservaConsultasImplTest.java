package ar.edu.utn.frc.club.observaciones.reserva;

import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CANCELADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONDICIONAL;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONFIRMADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.FINALIZADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.REACOMODO_PENDIENTE;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * Las tres consultas de A.6 contra PostgreSQL real (plan 2.1 y 8.1), con sus bordes. Reloj fijo
 * (reglas del equipo, regla 8): "ahora" es siempre ReservasDePrueba.AHORA. Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, ReservaConsultasImpl.class, ReservaConsultasImplTest.RelojFijo.class })
class ReservaConsultasImplTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private ReservaConsultas consultas;

    @Autowired
    private ReservaRepository repositorio;

    /** Turno del 15/11/2026 en UTC, por ejemplo franja("20:00", "21:00"). */
    private static FranjaHoraria franja(String inicio, String fin) {
        return new FranjaHoraria(Instant.parse("2026-11-15T" + inicio + ":00Z"), Instant.parse("2026-11-15T" + fin + ":00Z"));
    }

    private Reserva guardada(EstadoReserva estado, Long equipoId, FranjaHoraria franja) {
        return repositorio.save(ReservasDePrueba.enEstado(estado, equipoId, franja));
    }

    // --- equipoTieneReservaActiva (R17) ---------------------------------------------------------

    /** Plan 2.1: 20–21 y 21–22 no se superponen; tampoco 19–20 con 20–21. */
    @Test
    void losTurnosContiguosNoSeSuperponen() {
        guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("21:00", "22:00"), null)).isFalse();
        assertThat(consultas.equipoTieneReservaActiva(3L, franja("19:00", "20:00"), null)).isFalse();
    }

    @Test
    void unaSuperposicionParcialChoca() {
        guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:30", "21:30"), null)).isTrue();
        assertThat(consultas.equipoTieneReservaActiva(3L, franja("19:30", "20:30"), null)).isTrue();
    }

    @Test
    void laMismaFranjaYUnaDentroDeOtraChocan() {
        guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:00", "21:00"), null)).isTrue();
        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:00", "20:30"), null)).isTrue();
        assertThat(consultas.equipoTieneReservaActiva(3L, franja("19:00", "22:00"), null)).isTrue();
    }

    @Test
    void laReservaDeOtroEquipoNoChoca() {
        guardada(CONFIRMADA, 4L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:00", "21:00"), null)).isFalse();
    }

    /** R17: activa = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE. Una cancelada o finalizada libera el equipo. */
    @ParameterizedTest(name = "{0} cuenta: {1}")
    @CsvSource({ "CONFIRMADA, true", "CONDICIONAL, true", "REACOMODO_PENDIENTE, true",
            "CANCELADA, false", "FINALIZADA, false" })
    void soloCuentanLasReservasActivas(EstadoReserva estado, boolean cuenta) {
        guardada(estado, 3L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:00", "21:00"), null)).isEqualTo(cuenta);
    }

    /** R17 al modificar: la reserva no choca consigo misma. */
    @Test
    void excluirReservaIdNoCuentaEsaReserva() {
        Reserva propia = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:30", "21:30"), propia.getId())).isFalse();
        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:30", "21:30"), propia.getId() + 1000)).isTrue();
    }

    /** Excluir la propia no esconde a otra reserva que sí choca. */
    @Test
    void excluirLaPropiaSigueEncontrandoALasDemas() {
        Reserva propia = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));
        guardada(CONDICIONAL, 3L, franja("21:00", "22:00"));

        assertThat(consultas.equipoTieneReservaActiva(3L, franja("20:30", "21:30"), propia.getId())).isTrue();
    }

    // --- futurasActivasDeEquipo (proceso C) -----------------------------------------------------

    /** Decisión 0008, punto 3: futura = inicio > ahora. Un turno que empieza justo ahora ya no es futuro. */
    @Test
    void unTurnoQueEmpiezaAhoraNoEsFuturoYUnoQueEmpiezaUnSegundoDespuesSi() {
        Reserva empiezaAhora = guardada(CONFIRMADA, 3L, new FranjaHoraria(AHORA, AHORA.plus(Duration.ofHours(1))));
        Reserva empiezaDespues = guardada(CONFIRMADA, 3L,
                new FranjaHoraria(AHORA.plusSeconds(1), AHORA.plus(Duration.ofHours(1))));

        assertThat(consultas.futurasActivasDeEquipo(3L)).extracting(Reserva::getId)
                .containsExactly(empiezaDespues.getId())
                .doesNotContain(empiezaAhora.getId());
    }

    /** Solo activas (también las que ya están en REACOMODO_PENDIENTE: decisión 0008, punto 9) y solo de ese equipo. */
    @Test
    void soloLasActivasDeEseEquipo() {
        Reserva confirmada = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));
        Reserva condicional = guardada(CONDICIONAL, 3L, franja("21:00", "22:00"));
        Reserva reacomodo = guardada(REACOMODO_PENDIENTE, 3L, franja("22:00", "23:00"));
        guardada(CANCELADA, 3L, franja("20:00", "21:00"));
        guardada(FINALIZADA, 3L, franja("20:00", "21:00"));
        guardada(CONFIRMADA, 4L, franja("20:00", "21:00"));

        assertThat(consultas.futurasActivasDeEquipo(3L)).extracting(Reserva::getId)
                .containsExactly(confirmada.getId(), condicional.getId(), reacomodo.getId());
    }

    /** Ordenadas por inicio y, con el mismo inicio, por id: la reasignación siempre recorre en el mismo orden. */
    @Test
    void ordenadasPorInicioYDespuesPorId() {
        Reserva tarde = guardada(CONFIRMADA, 3L, franja("23:00", "23:30"));
        Reserva temprano1 = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));
        Reserva temprano2 = guardada(CONDICIONAL, 3L, franja("20:00", "21:00"));

        assertThat(consultas.futurasActivasDeEquipo(3L)).extracting(Reserva::getId)
                .containsExactly(temprano1.getId(), temprano2.getId(), tarde.getId());
    }

    // --- pendientesDeCierre (proceso B, paso 6) -------------------------------------------------

    /**
     * Decisión 0008, punto 4: fin < finAnteriorA estricto. Con finAnteriorA = ahora - 24 h, la que terminó
     * exactamente hace 24 h todavía no está pendiente; la que terminó hace 24 h y 1 s, sí.
     */
    @Test
    void elLimiteEsEstricto() {
        Instant limite = AHORA.minus(Duration.ofHours(24));
        Reserva justoEnElLimite = guardada(CONFIRMADA, 3L, new FranjaHoraria(limite.minus(Duration.ofHours(1)), limite));
        Reserva unSegundoAntes = guardada(CONFIRMADA, 3L,
                new FranjaHoraria(limite.minus(Duration.ofHours(1)), limite.minusSeconds(1)));

        assertThat(consultas.pendientesDeCierre(limite)).extracting(Reserva::getId)
                .containsExactly(unSegundoAntes.getId())
                .doesNotContain(justoEnElLimite.getId());
    }

    /** Solo CONFIRMADA o CONDICIONAL: REACOMODO_PENDIENTE no se cierra (dominio §11); las finales ya están cerradas. */
    @Test
    void soloLasConfirmadasYCondicionales() {
        FranjaHoraria pasada = new FranjaHoraria(AHORA.minus(Duration.ofDays(3)), AHORA.minus(Duration.ofDays(3)).plus(Duration.ofHours(1)));
        Reserva confirmada = guardada(CONFIRMADA, 3L, pasada);
        Reserva condicional = guardada(CONDICIONAL, 4L, pasada);
        guardada(REACOMODO_PENDIENTE, 1L, pasada);
        guardada(CANCELADA, 2L, pasada);
        guardada(FINALIZADA, 5L, pasada);

        assertThat(consultas.pendientesDeCierre(AHORA.minus(Duration.ofHours(24)))).extracting(Reserva::getId)
                .containsExactly(confirmada.getId(), condicional.getId());
    }

    @Test
    void ordenadasPorFinYDespuesPorId() {
        Instant base = AHORA.minus(Duration.ofDays(5));
        Reserva terminaDespues = guardada(CONFIRMADA, 3L, new FranjaHoraria(base, base.plus(Duration.ofHours(2))));
        Reserva terminaAntes1 = guardada(CONFIRMADA, 4L, new FranjaHoraria(base, base.plus(Duration.ofHours(1))));
        Reserva terminaAntes2 = guardada(CONDICIONAL, 2L, new FranjaHoraria(base, base.plus(Duration.ofHours(1))));

        assertThat(consultas.pendientesDeCierre(AHORA.minus(Duration.ofHours(24)))).extracting(Reserva::getId)
                .containsExactly(terminaAntes1.getId(), terminaAntes2.getId(), terminaDespues.getId());
    }

    // --- Adiciones de la decisión 0017, punto 3 (reevaluación horaria) ----------------------------

    private static FranjaHoraria deUnaHoraDesde(Instant inicio) {
        return new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1)));
    }

    @Test
    void buscarPorIdDevuelveLaReservaOVacio() {
        Reserva reserva = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.buscarPorId(reserva.getId())).containsSame(reserva);
        assertThat(consultas.buscarPorId(reserva.getId() + 1000)).isEmpty();
    }

    /** Decisión 0008, punto 3: un turno que empieza justo ahora ya no es futuro. Solo activas, de cualquier equipo. */
    @Test
    void futurasActivasDevuelveLosIdsDeLasActivasConInicioPosterior() {
        guardada(CONFIRMADA, 3L, deUnaHoraDesde(AHORA));
        Reserva confirmada = guardada(CONFIRMADA, 3L, deUnaHoraDesde(AHORA.plusSeconds(1)));
        Reserva condicional = guardada(CONDICIONAL, 4L, franja("20:00", "21:00"));
        Reserva reacomodo = guardada(REACOMODO_PENDIENTE, 1L, franja("22:00", "23:00"));
        guardada(CANCELADA, 3L, franja("20:00", "21:00"));
        guardada(FINALIZADA, 3L, franja("20:00", "21:00"));

        assertThat(consultas.futurasActivas(AHORA))
                .containsExactly(confirmada.getId(), condicional.getId(), reacomodo.getId());
    }

    @Test
    void futurasActivasOrdenaPorInicioYDespuesPorId() {
        Reserva tarde = guardada(CONFIRMADA, 3L, franja("23:00", "23:30"));
        Reserva temprano1 = guardada(CONFIRMADA, 3L, franja("20:00", "21:00"));
        Reserva temprano2 = guardada(CONDICIONAL, 4L, franja("20:00", "21:00"));

        assertThat(consultas.futurasActivas(AHORA))
                .containsExactly(temprano1.getId(), temprano2.getId(), tarde.getId());
    }

    /** R16: "si llega el inicio". Es el borde opuesto de futurasActivas: la que empieza justo ahora cae acá. */
    @Test
    void reacomodosEmpezadosIncluyeElInicioExactoYNoLoFuturo() {
        Reserva empiezaAhora = guardada(REACOMODO_PENDIENTE, 3L, deUnaHoraDesde(AHORA));
        Reserva yaEmpezo = guardada(REACOMODO_PENDIENTE, 4L, deUnaHoraDesde(AHORA.minusSeconds(1)));
        guardada(REACOMODO_PENDIENTE, 1L, deUnaHoraDesde(AHORA.plusSeconds(1)));

        assertThat(consultas.reacomodosEmpezados(AHORA)).containsExactly(yaEmpezo.getId(), empiezaAhora.getId());
    }

    @Test
    void reacomodosEmpezadosSoloMiraEseEstado() {
        for (EstadoReserva estado : EstadoReserva.values()) {
            if (estado != REACOMODO_PENDIENTE) {
                guardada(estado, 3L, deUnaHoraDesde(AHORA.minus(Duration.ofHours(2))));
            }
        }

        assertThat(consultas.reacomodosEmpezados(AHORA)).isEmpty();
    }

    /** Sin repetir y ordenados: cada equipo se consulta una vez por pasada. REACOMODO_PENDIENTE no cuenta. */
    @Test
    void equiposConReservasFuturasNoRepiteYSoloMiraConfirmadasYCondicionales() {
        guardada(CONFIRMADA, 4L, franja("20:00", "21:00"));
        guardada(CONDICIONAL, 4L, franja("21:00", "22:00"));
        guardada(CONFIRMADA, 2L, franja("20:00", "21:00"));
        guardada(REACOMODO_PENDIENTE, 1L, franja("20:00", "21:00"));
        guardada(CANCELADA, 5L, franja("20:00", "21:00"));
        guardada(FINALIZADA, 5L, franja("20:00", "21:00"));

        assertThat(consultas.equiposConReservasFuturas(AHORA)).containsExactly(2L, 4L);
    }

    @Test
    void equiposConReservasFuturasNoCuentaUnTurnoQueEmpiezaAhora() {
        guardada(CONFIRMADA, 3L, deUnaHoraDesde(AHORA));
        guardada(CONFIRMADA, 4L, deUnaHoraDesde(AHORA.plusSeconds(1)));

        assertThat(consultas.equiposConReservasFuturas(AHORA)).containsExactly(4L);
    }
}

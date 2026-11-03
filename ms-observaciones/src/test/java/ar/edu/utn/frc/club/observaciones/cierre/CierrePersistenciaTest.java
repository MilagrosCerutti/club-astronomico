package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultasImpl;

/** Lo que el cierre necesita de ReservaConsultas (decisión 0015, punto 1), contra PostgreSQL real (plan 2.1). */
@DataJpaTest
@Import({ PostgresDePrueba.class, ReservaConsultasImpl.class, CierrePersistenciaTest.RelojFijo.class })
class CierrePersistenciaTest {

    private static final Instant AHORA = Instant.parse("2026-11-15T05:00:00Z");
    private static final FranjaHoraria TURNO =
            new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z"));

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
    private TestEntityManager entidades;

    /** flush y clear: sin ellos, findById devolvería el objeto en memoria y no probaría la lectura de la base. */
    @Test
    void buscarPorIdLeeDeLaBaseLaReservaConSusAdvertencias() {
        Reserva reserva = new Reserva("22222222-2222-2222-2222-222222222222", CategoriaSocio.PLENO, 3L, 6L, 1L, TURNO, AHORA);
        reserva.confirmar(new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null,
                List.of(Advertencia.RIESGO_ROCIO), true, true, AHORA));
        Long id = entidades.persistAndFlush(reserva).getId();
        entidades.clear();

        assertThat(consultas.buscarPorId(id)).hasValueSatisfying(leida -> {
            assertThat(leida).isNotSameAs(reserva);
            assertThat(leida.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
            assertThat(leida.getFranja()).isEqualTo(TURNO);
            assertThat(leida.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        });
    }

    @Test
    void buscarPorIdDeUnaReservaQueNoExisteVieneVacio() {
        assertThat(consultas.buscarPorId(999_999L)).isEmpty();
    }

    @Test
    void buscarPorIdRechazaUnIdNulo() {
        assertThatNullPointerException().isThrownBy(() -> consultas.buscarPorId(null));
    }
}

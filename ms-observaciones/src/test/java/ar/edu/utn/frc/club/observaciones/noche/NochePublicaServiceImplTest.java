package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * quitarEquipo acotado contra PostgreSQL real, con sus dos caminos y el borde de "futura" (fin > ahora). Reloj fijo
 * (CLAUDE.md, regla 8): ahora es el 20/11/2026 a las 23:00 UTC. Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, NochePublicaServiceImplTest.RelojFijo.class })
class NochePublicaServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final Long EQUIPO = 1L;
    private static final Long OTRO_EQUIPO = 2L;
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String OTRO_INSTRUCTOR = "77777777-7777-7777-7777-777777777777";
    private static final String NOMBRE = "Instructor Uno";
    private static final int VISITANTES = 8;
    private static final FranjaHoraria MANIANA = new FranjaHoraria(Instant.parse("2026-11-21T22:00:00Z"),
            Instant.parse("2026-11-22T01:00:00Z"));

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private NochePublicaService servicio;

    @Autowired
    private NochePublicaRepository repositorio;

    /** Franja del 20/11/2026 en UTC, por ejemplo franja("20:00", "23:00"). */
    private static FranjaHoraria franja(String inicio, String fin) {
        return new FranjaHoraria(Instant.parse("2026-11-20T" + inicio + ":00Z"), Instant.parse("2026-11-20T" + fin + ":00Z"));
    }

    private void guardada(EstadoNoche estado, FranjaHoraria franja, EquipoAsignado... equipos) {
        repositorio.saveAndFlush(NochesDePrueba.enEstado(estado, franja, List.of(equipos), VISITANTES));
    }

    // Camino 1: no hay ninguna noche que lo use, no hace nada

    @Test
    void sinNochesNoHaceNada() {
        assertThatCode(() -> servicio.quitarEquipo(EQUIPO)).doesNotThrowAnyException();
    }

    /** Borde: una noche que termina justo ahora ya terminó. */
    @Test
    void unaNocheQueTerminaJustoAhoraNoCuenta() {
        guardada(EstadoNoche.PROGRAMADA, franja("20:00", "23:00"), new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThatCode(() -> servicio.quitarEquipo(EQUIPO)).doesNotThrowAnyException();
    }

    /** R20 no se aplica a una noche en CHARLA, y una FINALIZADA ya terminó. */
    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void unaNocheQueNoEstaProgramadaNoCuenta(EstadoNoche estado) {
        guardada(estado, MANIANA, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThatCode(() -> servicio.quitarEquipo(EQUIPO)).doesNotThrowAnyException();
    }

    @Test
    void unaNocheDeOtroEquipoNoCuenta() {
        guardada(EstadoNoche.PROGRAMADA, MANIANA, new EquipoAsignado(OTRO_EQUIPO, INSTRUCTOR, NOMBRE));

        assertThatCode(() -> servicio.quitarEquipo(EQUIPO)).doesNotThrowAnyException();
    }

    // Camino 2: hay una noche programada sin terminar que lo usa, lanza

    @Test
    void unaNocheProgramadaFuturaLanzaPorqueR20NoEstaImplementada() {
        guardada(EstadoNoche.PROGRAMADA, MANIANA, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> servicio.quitarEquipo(EQUIPO))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("R20 todavía no está implementada")
                .hasMessageContaining("el equipo 1");
    }

    /** Borde: termina un minuto después de ahora. Ya empezó, pero sigue PROGRAMADA y usa el equipo. */
    @Test
    void unaNocheYaEmpezadaQueNoTerminoCuenta() {
        guardada(EstadoNoche.PROGRAMADA, franja("20:00", "23:01"), new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> servicio.quitarEquipo(EQUIPO)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void enUnaNocheDeDosEquiposSoloCuentaParaLosSuyos() {
        guardada(EstadoNoche.PROGRAMADA, MANIANA,
                new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE), new EquipoAsignado(OTRO_EQUIPO, OTRO_INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> servicio.quitarEquipo(OTRO_EQUIPO)).isInstanceOf(UnsupportedOperationException.class);
        assertThatCode(() -> servicio.quitarEquipo(3L)).doesNotThrowAnyException();
    }

    @Test
    void sinEquipoEsUnErrorDeQuienLlama() {
        assertThatThrownBy(() -> servicio.quitarEquipo(null)).isInstanceOf(NullPointerException.class);
    }

    // Los otros dos métodos todavía no tienen su regla

    @Test
    void evaluarLasNochesProximasLanzaPorqueR19NoEstaImplementada() {
        assertThatThrownBy(() -> servicio.evaluarNochesProximas())
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("R19 todavía no está implementada");
    }

    @Test
    void finalizarLasNochesTerminadasLanzaPorqueElPasoNoEstaImplementado() {
        assertThatThrownBy(() -> servicio.finalizarNochesTerminadas())
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("proceso D, paso 6, todavía no está implementado");
    }
}

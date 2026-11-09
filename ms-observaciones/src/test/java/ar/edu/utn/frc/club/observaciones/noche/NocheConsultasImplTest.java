package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * Las dos consultas de A.6 contra PostgreSQL real (plan 2.1 y 8.1), con los bordes de la superposición
 * semiabierta de FranjaHoraria. La noche de referencia es del 20/11/2026 de 20:00 a 23:00 UTC.
 * Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NocheConsultasImpl.class })
class NocheConsultasImplTest {

    private static final Long EQUIPO = 1L;
    private static final Long OTRO_EQUIPO = 2L;
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String OTRO_INSTRUCTOR = "77777777-7777-7777-7777-777777777777";
    private static final String NOMBRE = "Instructor Uno";
    private static final int VISITANTES = 8;
    private static final FranjaHoraria NOCHE = franja("20:00", "23:00");

    @Autowired
    private NocheConsultas consultas;

    @Autowired
    private NochePublicaRepository repositorio;

    /** Franja del 20/11/2026 en UTC, por ejemplo franja("20:00", "23:00"). */
    private static FranjaHoraria franja(String inicio, String fin) {
        return new FranjaHoraria(Instant.parse("2026-11-20T" + inicio + ":00Z"), Instant.parse("2026-11-20T" + fin + ":00Z"));
    }

    private void guardada(EstadoNoche estado, FranjaHoraria franja, EquipoAsignado... equipos) {
        repositorio.saveAndFlush(NochesDePrueba.enEstado(estado, franja, List.of(equipos), VISITANTES));
    }

    // Equipo (R17)

    @ParameterizedTest(name = "{0}–{1}: {2}")
    @CsvSource({
            "17:00, 20:00, false",   // termina cuando empieza la noche
            "23:00, 23:30, false",   // empieza cuando termina la noche
            "19:00, 20:01, true",    // se cruza un minuto al principio
            "22:59, 23:30, true",    // se cruza un minuto al final
            "21:00, 22:00, true",    // contenida
            "19:00, 23:30, true",    // la contiene
            "20:00, 23:00, true"     // igual
    })
    void unaNocheProgramadaComprometeAlEquipoSoloSiSeSuperpone(String inicio, String fin, boolean esperado) {
        guardada(EstadoNoche.PROGRAMADA, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.equipoComprometido(EQUIPO, franja(inicio, fin))).isEqualTo(esperado);
    }

    /** R19: en CHARLA los equipos quedan libres. FINALIZADA ya terminó. */
    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void unaNocheQueNoEstaProgramadaNoComprometeAlEquipo(EstadoNoche estado) {
        guardada(estado, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.equipoComprometido(EQUIPO, NOCHE)).isFalse();
    }

    @Test
    void unaNocheDeOtroEquipoNoLoCompromete() {
        guardada(EstadoNoche.PROGRAMADA, NOCHE, new EquipoAsignado(OTRO_EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.equipoComprometido(EQUIPO, NOCHE)).isFalse();
    }

    @Test
    void enUnaNocheDeDosEquiposSoloComprometeALosSuyos() {
        guardada(EstadoNoche.PROGRAMADA, NOCHE,
                new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE), new EquipoAsignado(OTRO_EQUIPO, OTRO_INSTRUCTOR, NOMBRE));

        assertThat(consultas.equipoComprometido(OTRO_EQUIPO, NOCHE)).isTrue();
        assertThat(consultas.equipoComprometido(3L, NOCHE)).isFalse();
    }

    @Test
    void alcanzaConQueUnaDeSusNochesSeSuperponga() {
        guardada(EstadoNoche.PROGRAMADA, franja("01:00", "03:00"), new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));
        guardada(EstadoNoche.PROGRAMADA, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.equipoComprometido(EQUIPO, franja("22:00", "23:30"))).isTrue();
        assertThat(consultas.equipoComprometido(EQUIPO, franja("10:00", "12:00"))).isFalse();
    }

    @Test
    void sinNochesElEquipoEstaLibre() {
        assertThat(consultas.equipoComprometido(EQUIPO, NOCHE)).isFalse();
    }

    // Instructor (R18)

    @ParameterizedTest(name = "{0}–{1}: {2}")
    @CsvSource({
            "17:00, 20:00, false",
            "23:00, 23:30, false",
            "19:00, 20:01, true",
            "22:59, 23:30, true",
            "21:00, 22:00, true",
            "19:00, 23:30, true",
            "20:00, 23:00, true"
    })
    void unaNocheProgramadaComprometeAlInstructorSoloSiSeSuperpone(String inicio, String fin, boolean esperado) {
        guardada(EstadoNoche.PROGRAMADA, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.instructorComprometido(INSTRUCTOR, franja(inicio, fin))).isEqualTo(esperado);
    }

    /** R18: una noche en CHARLA también cuenta para la superposición de instructores. */
    @Test
    void unaNocheEnCharlaComprometeAlInstructor() {
        guardada(EstadoNoche.CHARLA, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.instructorComprometido(INSTRUCTOR, NOCHE)).isTrue();
    }

    @Test
    void unaNocheFinalizadaNoComprometeAlInstructor() {
        guardada(EstadoNoche.FINALIZADA, NOCHE, new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));

        assertThat(consultas.instructorComprometido(INSTRUCTOR, NOCHE)).isFalse();
    }

    @Test
    void unaNocheDeOtroInstructorNoLoCompromete() {
        guardada(EstadoNoche.PROGRAMADA, NOCHE, new EquipoAsignado(EQUIPO, OTRO_INSTRUCTOR, NOMBRE));

        assertThat(consultas.instructorComprometido(INSTRUCTOR, NOCHE)).isFalse();
    }

    @Test
    void enUnaNocheDeDosEquiposComprometeAlInstructorDeCualquieraDeEllos() {
        guardada(EstadoNoche.PROGRAMADA, NOCHE,
                new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE), new EquipoAsignado(OTRO_EQUIPO, OTRO_INSTRUCTOR, NOMBRE));

        assertThat(consultas.instructorComprometido(OTRO_INSTRUCTOR, NOCHE)).isTrue();
        assertThat(consultas.instructorComprometido("88888888-8888-8888-8888-888888888888", NOCHE)).isFalse();
    }
}

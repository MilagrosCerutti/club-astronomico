package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * El mapeo JPA de NochePublica contra PostgreSQL real (plan 2.1: Testcontainers, no H2). Cada test guarda,
 * vacía la caché de Hibernate (flush + clear) y vuelve a leer, así lo que se compara sale de la base.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class NochePublicaPersistenciaTest {

    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String OTRO_INSTRUCTOR = "77777777-7777-7777-7777-777777777777";
    private static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-20T23:00:00Z"),
            Instant.parse("2026-11-21T02:00:00Z"));

    @Autowired
    private NochePublicaRepository repositorio;

    @Autowired
    private TestEntityManager em;

    private NochePublica releida(NochePublica noche) {
        Long id = repositorio.saveAndFlush(noche).getId();
        em.clear();
        return repositorio.findById(id).orElseThrow();
    }

    @Test
    void guardaLaFranjaElEstadoYLosEquiposConSuInstructor() {
        NochePublica noche = new NochePublica(FRANJA,
                List.of(new EquipoAsignado(1L, INSTRUCTOR), new EquipoAsignado(2L, OTRO_INSTRUCTOR)));

        NochePublica leida = releida(noche);

        assertThat(leida.getId()).isNotNull();
        assertThat(leida.getFranja()).isEqualTo(FRANJA);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        // Sin @OrderColumn la base no garantiza el orden de la colección
        assertThat(leida.getEquipos()).containsExactlyInAnyOrder(
                new EquipoAsignado(1L, INSTRUCTOR), new EquipoAsignado(2L, OTRO_INSTRUCTOR));
    }

    /** Hibernate crea un CHECK con los valores del enum: los tres estados del dominio tienen que entrar. */
    @ParameterizedTest
    @EnumSource(EstadoNoche.class)
    void guardaCadaEstadoDelDominio(EstadoNoche estado) {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR)), estado);

        assertThat(releida(noche).getEstado()).isEqualTo(estado);
    }

    @Test
    void laListaQueSePasaAlCrearlaNoCambiaLaNoche() {
        List<EquipoAsignado> equipos = new ArrayList<>(List.of(new EquipoAsignado(1L, INSTRUCTOR)));
        NochePublica noche = new NochePublica(FRANJA, equipos);

        equipos.add(new EquipoAsignado(2L, OTRO_INSTRUCTOR));

        assertThat(noche.getEquipos()).containsExactly(new EquipoAsignado(1L, INSTRUCTOR));
    }

    @Test
    void losEquiposNoSeModificanDesdeAfuera() {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR)));

        assertThatThrownBy(() -> noche.getEquipos().add(new EquipoAsignado(2L, OTRO_INSTRUCTOR)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    /** La franja se valida al crear la noche: con inicio igual o posterior al fin, la noche no llega a existir. */
    @ParameterizedTest
    @CsvSource({
            "2026-11-21T02:00:00Z, 2026-11-21T02:00:00Z",
            "2026-11-21T02:00:00Z, 2026-11-20T23:00:00Z"
    })
    void noSeCreaConUnaFranjaInvalida(Instant inicio, Instant fin) {
        List<EquipoAsignado> equipos = List.of(new EquipoAsignado(1L, INSTRUCTOR));

        assertThatThrownBy(() -> new NochePublica(new FranjaHoraria(inicio, fin), equipos))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
    }

    @Test
    void noSeCreaSinFranjaNiSinEquipos() {
        assertThatThrownBy(() -> new NochePublica(null, List.of(new EquipoAsignado(1L, INSTRUCTOR))))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new NochePublica(FRANJA, null)).isInstanceOf(NullPointerException.class);
    }

    /** Aunque cambie el instructor, es el mismo equipo: el cupo (equipos × visitantes) quedaría mal. */
    @Test
    void noSePuedeRepetirUnEquipoEnLaMismaNoche() {
        List<EquipoAsignado> repetido = List.of(new EquipoAsignado(1L, INSTRUCTOR), new EquipoAsignado(1L, OTRO_INSTRUCTOR));

        assertThatThrownBy(() -> new NochePublica(FRANJA, repetido))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Un equipo no puede estar dos veces en la misma noche");
    }

    @Test
    void unEquipoAsignadoNecesitaEquipoEInstructor() {
        assertThatThrownBy(() -> new EquipoAsignado(null, INSTRUCTOR)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EquipoAsignado(1L, null)).isInstanceOf(NullPointerException.class);
    }
}

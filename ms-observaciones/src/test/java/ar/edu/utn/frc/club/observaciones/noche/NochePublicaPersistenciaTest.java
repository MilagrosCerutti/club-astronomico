package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import jakarta.persistence.PersistenceUnitUtil;

/**
 * El mapeo JPA de NochePublica contra PostgreSQL real (plan 2.1: Testcontainers, no H2). Cada test guarda,
 * vacía la caché de Hibernate (flush + clear) y vuelve a leer, así lo que se compara sale de la base.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class NochePublicaPersistenciaTest {

    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String OTRO_INSTRUCTOR = "77777777-7777-7777-7777-777777777777";
    private static final String NOMBRE = "Instructor Uno";
    private static final int VISITANTES = 8;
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
                List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE), new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE)), VISITANTES);

        NochePublica leida = releida(noche);

        assertThat(leida.getId()).isNotNull();
        assertThat(leida.getFranja()).isEqualTo(FRANJA);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        // Sin @OrderColumn la base no garantiza el orden de la colección
        assertThat(leida.getEquipos()).containsExactlyInAnyOrder(
                new EquipoAsignado(1L, INSTRUCTOR, NOMBRE), new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE));
    }

    /** Hibernate crea un CHECK con los valores del enum: los tres estados del dominio tienen que entrar. */
    @ParameterizedTest
    @EnumSource(EstadoNoche.class)
    void guardaCadaEstadoDelDominio(EstadoNoche estado) {
        NochePublica noche = NochesDePrueba.enEstado(estado, FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE)), VISITANTES);

        assertThat(releida(noche).getEstado()).isEqualTo(estado);
    }

    /**
     * Decisión 0024, punto 9. El EntityGraph hace un join: la noche de dos equipos no tiene que aparecer dos veces. Los
     * equipos se comprueban con isLoaded, porque tocar la colección la cargaría y el test pasaría sin el EntityGraph.
     */
    @Test
    void listarOrdenaPorIdYTraeLosEquipos() {
        Long primera = repositorio.saveAndFlush(new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE),
                new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE)), VISITANTES)).getId();
        Long segunda = repositorio.saveAndFlush(new NochePublica(FRANJA,
                List.of(new EquipoAsignado(3L, INSTRUCTOR, NOMBRE)), VISITANTES)).getId();
        em.clear();

        List<NochePublica> noches = repositorio.findAllByOrderByIdAsc();

        assertThat(noches).extracting(NochePublica::getId).containsExactly(primera, segunda);
        PersistenceUnitUtil unidad = em.getEntityManager().getEntityManagerFactory().getPersistenceUnitUtil();
        assertThat(noches).allSatisfy(noche -> assertThat(unidad.isLoaded(noche, "equipos")).isTrue());
        assertThat(noches.get(0).getEquipos()).hasSize(2);
    }

    @Test
    void guardaElCupoYLosIndicadoresDeClima() {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE),
                new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE)), VISITANTES);

        NochePublica leida = releida(noche);

        assertThat(leida.getCupo()).isEqualTo(16);
        assertThat(leida.isClimaEvaluado()).isFalse();
        assertThat(leida.isAvisoClimaNoConfirmado()).isFalse();
    }

    /** Una noche sin datos que después se pudo evaluar: los dos indicadores quedan en true (0027-noches-r19-r20.md, punto 6). */
    @Test
    void losIndicadoresDeClimaEnTrueLleganALaBase() {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE)), VISITANTES);
        noche.registrarAvisoClimaNoConfirmado();
        noche.registrarClimaFavorable();

        NochePublica leida = releida(noche);

        assertThat(leida.isClimaEvaluado()).isTrue();
        assertThat(leida.isAvisoClimaNoConfirmado()).isTrue();
    }

    /** R18: el cupo es la cantidad de equipos por los visitantes por equipo. */
    @ParameterizedTest(name = "{0} equipos × {1} visitantes = {2}")
    @CsvSource({ "1, 8, 8", "2, 8, 16", "3, 2, 6" })
    void elCupoEsEquiposPorVisitantes(int equipos, int visitantes, int esperado) {
        List<EquipoAsignado> asignados = LongStream.rangeClosed(1, equipos)
                .mapToObj(id -> new EquipoAsignado(id, "instructor-" + id, NOMBRE))
                .toList();

        assertThat(new NochePublica(FRANJA, asignados, visitantes).getCupo()).isEqualTo(esperado);
    }

    /** Decisión 0024, punto 3. NocheService responde el 422 antes: esta es la última defensa. */
    @Test
    void noSeCreaSinEquipos() {
        assertThatThrownBy(() -> new NochePublica(FRANJA, List.of(), VISITANTES))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("al menos un equipo");
    }

    /** NochesProperties no valida: sin este control, una clave faltante daría una noche con cupo 0 sin que nadie se entere. */
    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void noSeCreaConVisitantesEnCeroONegativo(int visitantes) {
        List<EquipoAsignado> equipos = List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> new NochePublica(FRANJA, equipos, visitantes))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("visitantes por equipo");
    }

    @Test
    void laListaQueSePasaAlCrearlaNoCambiaLaNoche() {
        List<EquipoAsignado> equipos = new ArrayList<>(List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE)));
        NochePublica noche = new NochePublica(FRANJA, equipos, VISITANTES);

        equipos.add(new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE));

        assertThat(noche.getEquipos()).containsExactly(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE));
    }

    @Test
    void losEquiposNoSeModificanDesdeAfuera() {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE)), VISITANTES);

        assertThatThrownBy(() -> noche.getEquipos().add(new EquipoAsignado(2L, OTRO_INSTRUCTOR, NOMBRE)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    /** La franja se valida al crear la noche: con inicio igual o posterior al fin, la noche no llega a existir. */
    @ParameterizedTest
    @CsvSource({
            "2026-11-21T02:00:00Z, 2026-11-21T02:00:00Z",
            "2026-11-21T02:00:00Z, 2026-11-20T23:00:00Z"
    })
    void noSeCreaConUnaFranjaInvalida(Instant inicio, Instant fin) {
        List<EquipoAsignado> equipos = List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> new NochePublica(new FranjaHoraria(inicio, fin), equipos, VISITANTES))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
    }

    @Test
    void noSeCreaSinFranjaNiSinEquipos() {
        assertThatThrownBy(() -> new NochePublica(null, List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE)), VISITANTES))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new NochePublica(FRANJA, null, VISITANTES)).isInstanceOf(NullPointerException.class);
    }

    /** Aunque cambie el instructor, es el mismo equipo: el cupo (equipos × visitantes) quedaría mal. */
    @Test
    void noSePuedeRepetirUnEquipoEnLaMismaNoche() {
        List<EquipoAsignado> repetido = List.of(new EquipoAsignado(1L, INSTRUCTOR, NOMBRE), new EquipoAsignado(1L, OTRO_INSTRUCTOR, NOMBRE));

        assertThatThrownBy(() -> new NochePublica(FRANJA, repetido, VISITANTES))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Un equipo no puede estar dos veces en la misma noche");
    }

    @Test
    void unEquipoAsignadoNecesitaEquipoEInstructor() {
        assertThatThrownBy(() -> new EquipoAsignado(null, INSTRUCTOR, NOMBRE)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EquipoAsignado(1L, null, NOMBRE)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EquipoAsignado(1L, INSTRUCTOR, null)).isInstanceOf(NullPointerException.class);
    }
}

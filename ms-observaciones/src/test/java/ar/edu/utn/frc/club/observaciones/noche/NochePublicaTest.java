package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/** Las transiciones de la noche (proceso D, R20, Anexo C.7 y decisión 0024, punto 10), sin Spring ni base. */
class NochePublicaTest {

    private static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-20T23:00:00Z"),
            Instant.parse("2026-11-21T02:00:00Z"));
    private static final EquipoAsignado UNO = new EquipoAsignado(1L, "instructor-1", "Instructor Uno");
    private static final EquipoAsignado DOS = new EquipoAsignado(2L, "instructor-2", "Instructor Dos");
    private static final EquipoAsignado TRES = new EquipoAsignado(3L, "instructor-3", "Instructor Tres");

    private static NochePublica conEquipos(int visitantes, EquipoAsignado... equipos) {
        return new NochePublica(FRANJA, List.of(equipos), visitantes);
    }

    private static NochePublica enEstado(EstadoNoche estado) {
        return NochesDePrueba.enEstado(estado, FRANJA, List.of(UNO), 8);
    }

    private static void esTransicionInvalida(ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
    }

    // pasarACharla

    @Test
    void desdeProgramadaPasaACharla() {
        NochePublica noche = conEquipos(8, UNO, DOS);

        noche.pasarACharla();

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(noche.getEquipos()).containsExactly(UNO, DOS);
        assertThat(noche.isClimaEvaluado()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noPasaACharlaSiNoEstaProgramada(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        esTransicionInvalida(noche::pasarACharla);
    }

    // finalizar

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "PROGRAMADA", "CHARLA" })
    void finalizaDesdeProgramadaYDesdeCharla(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        noche.finalizar();

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
    }

    @Test
    void unaNocheFinalizadaNoSeVuelveAFinalizar() {
        NochePublica noche = enEstado(EstadoNoche.FINALIZADA);

        esTransicionInvalida(noche::finalizar);
    }

    // Clima (R19, 0027-noches-r19-r20.md, punto 6)

    @Test
    void conClimaFavorableQuedaEvaluadaYSigueProgramada() {
        NochePublica noche = conEquipos(8, UNO, DOS);

        noche.registrarClimaFavorable();

        assertThat(noche.isClimaEvaluado()).isTrue();
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(noche.isAvisoClimaNoConfirmado()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noSeRegistraElClimaFavorableSiNoEstaProgramada(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        esTransicionInvalida(noche::registrarClimaFavorable);

        assertThat(noche.isClimaEvaluado()).isFalse();
    }

    /** R19 y Anexo C.7: pasa a CHARLA y queda evaluada, sin reprogramar, y el cupo y los equipos no cambian. */
    @Test
    void conClimaDesfavorablePasaACharlaYQuedaEvaluada() {
        NochePublica noche = conEquipos(8, UNO, DOS);

        noche.registrarClimaDesfavorable();

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.isClimaEvaluado()).isTrue();
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(noche.getEquipos()).containsExactly(UNO, DOS);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noSeRegistraElClimaDesfavorableSiNoEstaProgramada(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        esTransicionInvalida(noche::registrarClimaDesfavorable);

        assertThat(noche.isClimaEvaluado()).isFalse();
    }

    /** Anexo C.7: sin datos no se marca climaEvaluado, para que la pasada siguiente reintente. */
    @Test
    void elAvisoDeClimaNoConfirmadoNoMarcaElClimaEvaluado() {
        NochePublica noche = conEquipos(8, UNO, DOS);

        noche.registrarAvisoClimaNoConfirmado();

        assertThat(noche.isAvisoClimaNoConfirmado()).isTrue();
        assertThat(noche.isClimaEvaluado()).isFalse();
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noSeRegistraElAvisoDeClimaSiNoEstaProgramada(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        esTransicionInvalida(noche::registrarAvisoClimaNoConfirmado);

        assertThat(noche.isAvisoClimaNoConfirmado()).isFalse();
    }

    // quitarEquipo (R20)

    @Test
    void quitarUnEquipoBajaElCupoYLoSaca() {
        NochePublica noche = conEquipos(8, UNO, DOS, TRES);

        noche.quitarEquipo(2L);

        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(noche.getEquipos()).containsExactly(UNO, TRES);
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
    }

    @Test
    void quitarDosEquiposSeguidosBajaElCupoCadaVez() {
        NochePublica noche = conEquipos(8, UNO, DOS, TRES);

        noche.quitarEquipo(1L);
        noche.quitarEquipo(2L);

        assertThat(noche.getCupo()).isEqualTo(8);
        assertThat(noche.getEquipos()).containsExactly(TRES);
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
    }

    /** Decisión 0024, punto 10: baja lo que aportó el equipo, sin depender de noches.visitantes-por-equipo. */
    @Test
    void elCupoBajaLoQueAportoElEquipo() {
        NochePublica noche = conEquipos(2, UNO, DOS);

        noche.quitarEquipo(1L);

        assertThat(noche.getCupo()).isEqualTo(2);
    }

    /** R20 y Anexo C.7: el último equipo queda registrado, la noche pasa a CHARLA y el cupo no baja. */
    @Test
    void alQuitarElUltimoEquipoPasaACharlaYElCupoNoBaja() {
        NochePublica noche = conEquipos(8, UNO);

        noche.quitarEquipo(1L);

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.getCupo()).isEqualTo(8);
        assertThat(noche.getEquipos()).containsExactly(UNO);
        assertThat(noche.isClimaEvaluado()).isFalse();
    }

    @Test
    void quitarUnEquipoQueNoEstaNoHaceNada() {
        NochePublica noche = conEquipos(8, UNO, DOS);

        noche.quitarEquipo(99L);

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(noche.getEquipos()).containsExactly(UNO, DOS);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noSeQuitaUnEquipoSiNoEstaProgramada(EstadoNoche estado) {
        NochePublica noche = enEstado(estado);

        esTransicionInvalida(() -> noche.quitarEquipo(1L));
    }

    /** Decisión 0024-noches-crear.md, punto 10. Con dos equipos no se llega a pasarACharla(), que también lanzaría el 409. */
    @Test
    void enCharlaConDosEquiposNoSeQuitaNingunoYElCupoNoCambia() {
        NochePublica noche = NochesDePrueba.enEstado(EstadoNoche.CHARLA, FRANJA, List.of(UNO, DOS), 8);

        esTransicionInvalida(() -> noche.quitarEquipo(1L));

        assertThat(noche.getEquipos()).containsExactly(UNO, DOS);
        assertThat(noche.getCupo()).isEqualTo(16);
    }
}

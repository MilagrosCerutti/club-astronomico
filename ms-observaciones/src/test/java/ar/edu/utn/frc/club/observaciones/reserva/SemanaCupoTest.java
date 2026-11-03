package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/** Bordes de la semana de R2 (plan 2.1). El 16/11/2026 es lunes, y su 00:00 argentino es 03:00 UTC. */
class SemanaCupoTest {

    private static final FranjaHoraria SEMANA_ANTERIOR =
            semana("2026-11-09T03:00:00Z", "2026-11-16T03:00:00Z");
    private static final FranjaHoraria SEMANA_DEL_16 =
            semana("2026-11-16T03:00:00Z", "2026-11-23T03:00:00Z");
    private static final FranjaHoraria SEMANA_SIGUIENTE =
            semana("2026-11-23T03:00:00Z", "2026-11-30T03:00:00Z");

    private static FranjaHoraria semana(String lunes, String lunesSiguiente) {
        return new FranjaHoraria(Instant.parse(lunes), Instant.parse(lunesSiguiente));
    }

    private static FranjaHoraria semanaDe(String instante) {
        return SemanaCupo.semanaQueContiene(Instant.parse(instante));
    }

    @Test
    void unMiercolesEstaEnLaSemanaDeSuLunes() {
        assertThat(semanaDe("2026-11-18T12:00:00Z")).isEqualTo(SEMANA_DEL_16);
    }

    @Test
    void elLunesALasCeroHorasArgentinasYaEsDeLaSemanaNueva() {
        assertThat(semanaDe("2026-11-16T03:00:00Z")).isEqualTo(SEMANA_DEL_16);
    }

    /** En UTC ya es lunes, pero en Argentina todavía es domingo a las 23:59:59: calcularlo en UTC daría otra semana. */
    @Test
    void unSegundoAntesTodaviaEsDeLaSemanaAnterior() {
        assertThat(semanaDe("2026-11-16T02:59:59Z")).isEqualTo(SEMANA_ANTERIOR);
    }

    /** El intervalo es semiabierto: el lunes siguiente ya no es de esta semana. */
    @Test
    void elLunesSiguienteEsDeLaOtraSemana() {
        assertThat(semanaDe("2026-11-23T03:00:00Z")).isEqualTo(SEMANA_SIGUIENTE);
    }

    /** El 01/01/2027 es viernes: su lunes está en el año anterior. */
    @Test
    void unaSemanaPuedeCruzarDeAnio() {
        assertThat(semanaDe("2027-01-01T12:00:00Z")).isEqualTo(semana("2026-12-28T03:00:00Z", "2027-01-04T03:00:00Z"));
    }
}

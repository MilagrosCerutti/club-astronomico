package ar.edu.utn.frc.club.socios.habilitacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Anexo A.2: AVANZADA incluye a BASICA (R3). */
class TipoHabilitacionTest {

    @Test
    void avanzadaIncluyeBasicaYAvanzada() {
        assertThat(TipoHabilitacion.AVANZADA.incluye(TipoHabilitacion.BASICA)).isTrue();
        assertThat(TipoHabilitacion.AVANZADA.incluye(TipoHabilitacion.AVANZADA)).isTrue();
    }

    @Test
    void basicaIncluyeSoloBasica() {
        assertThat(TipoHabilitacion.BASICA.incluye(TipoHabilitacion.BASICA)).isTrue();
        assertThat(TipoHabilitacion.BASICA.incluye(TipoHabilitacion.AVANZADA)).isFalse();
    }
}

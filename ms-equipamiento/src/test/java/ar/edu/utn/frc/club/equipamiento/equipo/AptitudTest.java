package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AptitudTest {

    @Test
    void planetariaAceptaTambienAmbas() {
        assertThat(Aptitud.PLANETARIA.compatibles()).containsExactlyInAnyOrder(Aptitud.PLANETARIA, Aptitud.AMBAS);
    }

    @Test
    void cieloProfundoAceptaTambienAmbas() {
        assertThat(Aptitud.CIELO_PROFUNDO.compatibles())
                .containsExactlyInAnyOrder(Aptitud.CIELO_PROFUNDO, Aptitud.AMBAS);
    }

    @Test
    void ambasSoloAceptaAmbas() {
        assertThat(Aptitud.AMBAS.compatibles()).containsExactly(Aptitud.AMBAS);
    }
}

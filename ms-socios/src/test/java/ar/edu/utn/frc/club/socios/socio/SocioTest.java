package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SocioTest {

    @Test
    void unSocioActivoEstaActivo() {
        Socio pleno = new Socio("22222222-2222-2222-2222-222222222222", "Socio Pleno",
                CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);

        assertThat(pleno.estaActivo()).isTrue();
    }

    @Test
    void unSocioInactivoNoEstaActivo() {
        Socio inactivo = new Socio("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "Socio Inactivo",
                CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true);

        assertThat(inactivo.estaActivo()).isFalse();
    }
}

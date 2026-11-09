package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class SocioTest {

    private static final String NUEVO = "12345678-90ab-cdef-1234-567890abcdef";

    private static Socio pleno() {
        return new Socio("22222222-2222-2222-2222-222222222222", "Socio Pleno",
                CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);
    }

    @Test
    void unSocioActivoEstaActivo() {
        assertThat(pleno().estaActivo()).isTrue();
    }

    @Test
    void unSocioInactivoNoEstaActivo() {
        Socio inactivo = new Socio("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "Socio Inactivo",
                CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true);

        assertThat(inactivo.estaActivo()).isFalse();
    }

    // Persistable (decisión 0023, punto 5)

    /** Recién creado con el constructor: save() lo guarda con persist, un INSERT. */
    @Test
    void unSocioCreadoConElConstructorEsNuevo() {
        assertThat(pleno().isNew()).isTrue();
    }

    /** Lo que hacen @PostLoad y @PostPersist: después de leerlo o guardarlo, save() haría merge. */
    @Test
    void despuesDeGuardarloOLeerloYaNoEsNuevo() {
        Socio socio = pleno();

        socio.marcarComoGuardado();

        assertThat(socio.isNew()).isFalse();
    }

    // Alta y cambios (decisión 0023, punto 4)

    @Test
    void elAltaLoCreaActivoYNuevo() {
        Socio socio = Socio.alta(NUEVO, "Socio Nuevo", CategoriaSocio.INICIAL, false);

        assertThat(socio.getId()).isEqualTo(NUEVO);
        assertThat(socio.getNombre()).isEqualTo("Socio Nuevo");
        assertThat(socio.getCategoria()).isEqualTo(CategoriaSocio.INICIAL);
        assertThat(socio.getEstado()).isEqualTo(EstadoSocio.ACTIVO);
        assertThat(socio.isCuotaAlDia()).isFalse();
        assertThat(socio.isNew()).isTrue();
    }

    @Test
    void modificarCambiaSoloElNombreYElEstado() {
        Socio socio = pleno();

        socio.modificar("Otro Nombre", EstadoSocio.INACTIVO);

        assertThat(socio.getNombre()).isEqualTo("Otro Nombre");
        assertThat(socio.getEstado()).isEqualTo(EstadoSocio.INACTIVO);
        assertThat(socio.getCategoria()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(socio.isCuotaAlDia()).isTrue();
    }

    @Test
    void cambiarCuotaCambiaSoloLaCuota() {
        Socio socio = pleno();

        socio.cambiarCuota(false);

        assertThat(socio.isCuotaAlDia()).isFalse();
        assertThat(socio.getNombre()).isEqualTo("Socio Pleno");
        assertThat(socio.getCategoria()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(socio.getEstado()).isEqualTo(EstadoSocio.ACTIVO);
    }

    @Test
    void cambiarCategoriaCambiaSoloLaCategoria() {
        Socio socio = pleno();

        socio.cambiarCategoria(CategoriaSocio.INVESTIGADOR);

        assertThat(socio.getCategoria()).isEqualTo(CategoriaSocio.INVESTIGADOR);
        assertThat(socio.getNombre()).isEqualTo("Socio Pleno");
        assertThat(socio.getEstado()).isEqualTo(EstadoSocio.ACTIVO);
        assertThat(socio.isCuotaAlDia()).isTrue();
    }

    @Test
    void losCambiosNoAceptanNull() {
        Socio socio = pleno();

        assertThatNullPointerException().isThrownBy(() -> socio.modificar(null, EstadoSocio.ACTIVO));
        assertThatNullPointerException().isThrownBy(() -> socio.modificar("Socio Pleno", null));
        assertThatNullPointerException().isThrownBy(() -> socio.cambiarCategoria(null));
    }
}

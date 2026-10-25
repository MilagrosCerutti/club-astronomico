package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;

/** Los equipos de prueba de la sección 2.8 del plan y el filtro de aptitud de A.3. */
class FakeEquipamientoClientTest {

    private final FakeEquipamientoClient cliente = new FakeEquipamientoClient();

    @Test
    void obtieneElDobsonAConSusDatos() {
        Equipo dobson = cliente.obtenerEquipo(3L);

        assertThat(dobson.nombre()).isEqualTo("Dobson 200 mm A");
        assertThat(dobson.tipo()).isEqualTo(TipoEquipo.TELESCOPIO);
        assertThat(dobson.estado()).isEqualTo(EstadoEquipo.OPERATIVO);
        assertThat(dobson.aptitud()).isEqualTo(Aptitud.CIELO_PROFUNDO);
        assertThat(dobson.habilitacionRequerida()).isEqualTo(TipoHabilitacion.BASICA);
        assertThat(dobson.umbralVientoKmh()).isEqualTo(20.0);
        assertThat(dobson.horasMantenimiento()).isEqualTo(40.0);
    }

    @Test
    void unEquipoQueNoExisteDaEquipoNoEncontrado() {
        assertThatExceptionOfType(RecursoNoEncontradoException.class)
                .isThrownBy(() -> cliente.obtenerEquipo(99L))
                .extracting(RecursoNoEncontradoException::getCodigo).isEqualTo("EQUIPO_NO_ENCONTRADO");
    }

    /** A.3: CIELO_PROFUNDO también devuelve los AMBAS. Plan C.4: con el Dobson A roto, los candidatos son 1 y 4. */
    @Test
    void losTelescopiosDeCieloProfundoIncluyenAlPrincipal() {
        assertThat(cliente.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO))
                .extracting(Equipo::id).containsExactly(1L, 3L, 4L);
    }

    @Test
    void losTelescopiosPlanetariosIncluyenAlPrincipal() {
        assertThat(cliente.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.PLANETARIA))
                .extracting(Equipo::id).containsExactly(1L, 2L);
    }

    @Test
    void laCamaraEsLaUnicaDeSuTipo() {
        assertThat(cliente.buscarOperativos(TipoEquipo.CAMARA, Aptitud.CIELO_PROFUNDO))
                .extracting(Equipo::id).containsExactly(5L);
    }
}

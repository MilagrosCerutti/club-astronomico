package ar.edu.utn.frc.club.observaciones.cliente.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;

/** Los socios de prueba de la sección 2.8 del plan, como los va a ver quien programe contra el fake. */
class FakeSociosClientTest {

    private static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");

    private final FakeSociosClient cliente = new FakeSociosClient(Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void elSocioInicialTieneCupoUno() {
        Elegibilidad e = cliente.consultarElegibilidad("11111111-1111-1111-1111-111111111111", TipoHabilitacion.BASICA);

        assertThat(e.categoria()).isEqualTo(CategoriaSocio.INICIAL);
        assertThat(e.cupoSemanal()).isEqualTo(1);
        assertThat(e.activo()).isTrue();
        assertThat(e.cuotaAlDia()).isTrue();
        assertThat(e.suspendidoHasta()).isNull();
        assertThat(e.habilitado()).isTrue();
    }

    @Test
    void elSocioMorosoNoTieneLaCuotaAlDia() {
        assertThat(cliente.consultarElegibilidad("44444444-4444-4444-4444-444444444444", null).cuotaAlDia()).isFalse();
    }

    @Test
    void elSocioSuspendidoEstaSuspendidoTreintaDiasDesdeAhora() {
        assertThat(cliente.consultarElegibilidad("55555555-5555-5555-5555-555555555555", null).suspendidoHasta())
                .isEqualTo(Instant.parse("2026-12-10T21:00:00Z"));
    }

    @Test
    void elSocioInactivoNoEstaActivo() {
        assertThat(cliente.consultarElegibilidad("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", null).activo()).isFalse();
    }

    @Test
    void elSocioPlenoNoTieneLaHabilitacionAvanzada() {
        assertThat(cliente.consultarElegibilidad("22222222-2222-2222-2222-222222222222", TipoHabilitacion.AVANZADA)
                .habilitado()).isFalse();
    }

    /** A.2: AVANZADA incluye a BASICA. */
    @Test
    void elInvestigadorTieneLaAvanzadaYTambienLaBasica() {
        String investigador = "33333333-3333-3333-3333-333333333333";

        assertThat(cliente.consultarElegibilidad(investigador, TipoHabilitacion.AVANZADA).habilitado()).isTrue();
        assertThat(cliente.consultarElegibilidad(investigador, TipoHabilitacion.BASICA).habilitado()).isTrue();
        assertThat(cliente.consultarElegibilidad(investigador, null).cupoSemanal()).isEqualTo(4);
    }

    /** A.3: si no se pide habilitación, habilitado es true. */
    @Test
    void sinHabilitacionPedidaEstaHabilitado() {
        assertThat(cliente.consultarElegibilidad("22222222-2222-2222-2222-222222222222", null).habilitado()).isTrue();
    }

    @Test
    void unSubQueNoEsSocioDaSocioNoEncontrado() {
        assertThatExceptionOfType(RecursoNoEncontradoException.class)
                .isThrownBy(() -> cliente.consultarElegibilidad("no-existe", null))
                .extracting(RecursoNoEncontradoException::getCodigo).isEqualTo("SOCIO_NO_ENCONTRADO");
    }

    /** Decisión 0014, punto 5: la excepción que va a lanzar el cliente real, con el mismo detail que ms-socios. */
    @Test
    void laElegibilidadDeUnSubQueNoEsSocioLanzaSocioNoEncontrado() {
        assertThatExceptionOfType(SocioNoEncontradoException.class)
                .isThrownBy(() -> cliente.consultarElegibilidad("no-existe", null))
                .withMessage("No existe el socio no-existe");
    }

    /** Decisión 0014, punto 5: igual que la elegibilidad. El instructor tampoco es socio (plan 2.8). */
    @ParameterizedTest
    @ValueSource(strings = { "no-existe", "66666666-6666-6666-6666-666666666666" })
    void registrarLaInasistenciaDeUnSubQueNoEsSocioLanzaSocioNoEncontrado(String sub) {
        assertThatExceptionOfType(SocioNoEncontradoException.class)
                .isThrownBy(() -> cliente.registrarInasistencia(sub, 42L, AHORA, MotivoInasistencia.CANCELACION_TARDIA))
                .withMessage("No existe el socio " + sub)
                .extracting(SocioNoEncontradoException::getCodigo).isEqualTo("SOCIO_NO_ENCONTRADO");
    }

    @Test
    void registrarLaInasistenciaDeUnSocioNoLanzaNada() {
        assertThatCode(() -> cliente.registrarInasistencia("22222222-2222-2222-2222-222222222222", 42L, AHORA,
                MotivoInasistencia.CANCELACION_TARDIA)).doesNotThrowAnyException();
    }

    /** Plan 2.8: el instructor no es socio. */
    @Test
    void elInstructorNoEsSocio() {
        assertThatExceptionOfType(RecursoNoEncontradoException.class)
                .isThrownBy(() -> cliente.consultarElegibilidad("66666666-6666-6666-6666-666666666666", null))
                .extracting(RecursoNoEncontradoException::getCodigo).isEqualTo("SOCIO_NO_ENCONTRADO");
    }
}

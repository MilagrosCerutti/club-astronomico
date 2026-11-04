package ar.edu.utn.frc.club.socios.habilitacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/** HabilitacionService con los repositorios simulados (decisión 0022, punto 4). */
@ExtendWith(MockitoExtension.class)
class HabilitacionServiceTest {

    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";
    private static final Instant ENERO = Instant.parse("2026-01-10T15:00:00Z");
    private static final Instant JUNIO = Instant.parse("2026-06-10T15:00:00Z");

    @Mock
    private SocioRepository socios;

    @Mock
    private HabilitacionRepository habilitaciones;

    @InjectMocks
    private HabilitacionService servicio;

    private static Habilitacion habilitacion(long id, Socio socio, TipoHabilitacion tipo, Instant fecha) {
        Habilitacion habilitacion = new Habilitacion(socio, tipo, fecha);
        ReflectionTestUtils.setField(habilitacion, "id", id);
        return habilitacion;
    }

    /** Devuelve lo que trae el repositorio, en su orden (el ORDER BY id lo prueba ConsultasDeSocioIntegracionTest). */
    @Test
    void listarDeMapeaCadaHabilitacion() {
        Socio socio = new Socio(INVESTIGADOR, "Socio Investigador", CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO,
                true);
        given(socios.existsById(INVESTIGADOR)).willReturn(true);
        given(habilitaciones.findBySocioIdOrderByIdAsc(INVESTIGADOR)).willReturn(List.of(
                habilitacion(3, socio, TipoHabilitacion.BASICA, ENERO),
                habilitacion(7, socio, TipoHabilitacion.AVANZADA, JUNIO)));

        assertThat(servicio.listarDe(INVESTIGADOR)).containsExactly(
                new HabilitacionDTO(3L, INVESTIGADOR, TipoHabilitacion.BASICA, ENERO),
                new HabilitacionDTO(7L, INVESTIGADOR, TipoHabilitacion.AVANZADA, JUNIO));
    }

    /** Un socio recién dado de alta todavía no tiene habilitaciones (decisión 0022, punto 4). */
    @Test
    void listarDeUnSocioSinHabilitacionesDevuelveUnaListaVacia() {
        given(socios.existsById(INVESTIGADOR)).willReturn(true);
        given(habilitaciones.findBySocioIdOrderByIdAsc(INVESTIGADOR)).willReturn(List.of());

        assertThat(servicio.listarDe(INVESTIGADOR)).isEmpty();
    }

    /** Sin la pregunta por el socio, un sub que no es socio respondería una lista vacía en lugar de 404. */
    @Test
    void listarDeUnoQueNoEsSocioLanza404SinBuscarSusHabilitaciones() {
        given(socios.existsById(NO_SOCIO)).willReturn(false);

        assertThatThrownBy(() -> servicio.listarDe(NO_SOCIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO);
        verify(habilitaciones, never()).findBySocioIdOrderByIdAsc(any());
    }
}

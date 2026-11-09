package ar.edu.utn.frc.club.socios.habilitacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionService.Resultado;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionPedido;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/** HabilitacionService con los repositorios simulados y un Clock fijo (decisión 0023, puntos 4 y 7). */
@ExtendWith(MockitoExtension.class)
class HabilitacionServiceTest {

    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";
    private static final Instant ENERO = Instant.parse("2026-01-10T15:00:00Z");
    private static final Instant JUNIO = Instant.parse("2026-06-10T15:00:00Z");
    private static final Instant AHORA = Instant.parse("2026-11-20T18:30:00Z");

    private static final Socio SOCIO = new Socio(INVESTIGADOR, "Socio Investigador", CategoriaSocio.INVESTIGADOR,
            EstadoSocio.ACTIVO, true);

    @Mock
    private SocioRepository socios;

    @Mock
    private HabilitacionRepository habilitaciones;

    private HabilitacionService servicio() {
        return new HabilitacionService(socios, habilitaciones, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static Habilitacion habilitacion(long id, Socio socio, TipoHabilitacion tipo, Instant fecha) {
        Habilitacion habilitacion = new Habilitacion(socio, tipo, fecha);
        ReflectionTestUtils.setField(habilitacion, "id", id);
        return habilitacion;
    }

    /** El socio existe (con el bloqueo) y tiene estas habilitaciones. */
    private void tiene(Socio socio, Habilitacion... lista) {
        given(socios.buscarParaActualizar(socio.getId())).willReturn(Optional.of(socio));
        given(habilitaciones.findBySocioIdOrderByIdAsc(socio.getId())).willReturn(List.of(lista));
    }

    private void guardarConId(long id) {
        given(habilitaciones.save(any(Habilitacion.class))).willAnswer(pedido -> {
            Habilitacion guardada = pedido.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", id);
            return guardada;
        });
    }

    // Consulta

    /** Devuelve lo que trae el repositorio, en su orden (el ORDER BY id lo prueba ConsultasDeSocioIntegracionTest). */
    @Test
    void listarDeMapeaCadaHabilitacion() {
        given(socios.existsById(INVESTIGADOR)).willReturn(true);
        given(habilitaciones.findBySocioIdOrderByIdAsc(INVESTIGADOR)).willReturn(List.of(
                habilitacion(3, SOCIO, TipoHabilitacion.BASICA, ENERO),
                habilitacion(7, SOCIO, TipoHabilitacion.AVANZADA, JUNIO)));

        assertThat(servicio().listarDe(INVESTIGADOR)).containsExactly(
                new HabilitacionDTO(3L, INVESTIGADOR, TipoHabilitacion.BASICA, ENERO),
                new HabilitacionDTO(7L, INVESTIGADOR, TipoHabilitacion.AVANZADA, JUNIO));
    }

    /** Un socio recién dado de alta todavía no tiene habilitaciones (decisión 0023, punto 4). */
    @Test
    void listarDeUnSocioSinHabilitacionesDevuelveUnaListaVacia() {
        given(socios.existsById(INVESTIGADOR)).willReturn(true);
        given(habilitaciones.findBySocioIdOrderByIdAsc(INVESTIGADOR)).willReturn(List.of());

        assertThat(servicio().listarDe(INVESTIGADOR)).isEmpty();
    }

    /** Sin la pregunta por el socio, un sub que no es socio respondería una lista vacía en lugar de 404. */
    @Test
    void listarDeUnoQueNoEsSocioLanza404SinBuscarSusHabilitaciones() {
        given(socios.existsById(NO_SOCIO)).willReturn(false);

        assertThatThrownBy(() -> servicio().listarDe(NO_SOCIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO);
        verify(habilitaciones, never()).findBySocioIdOrderByIdAsc(any());
    }

    // Otorgar (decisión 0023, punto 7)

    /** Nueva: se guarda con el socio, el tipo y la fecha del Clock, y es un 201. */
    @Test
    void otorgarUnaQueNoTieneLaGuardaConLaFechaDelClock() {
        tiene(SOCIO);
        guardarConId(9);

        Resultado resultado = servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.BASICA));

        ArgumentCaptor<Habilitacion> guardada = ArgumentCaptor.forClass(Habilitacion.class);
        verify(habilitaciones).save(guardada.capture());
        assertThat(guardada.getValue().getSocio()).isSameAs(SOCIO);
        assertThat(resultado.nueva()).isTrue();
        assertThat(resultado.respuesta())
                .isEqualTo(new HabilitacionDTO(9L, INVESTIGADOR, TipoHabilitacion.BASICA, AHORA));
    }

    @Test
    void otorgarLaMismaOtraVezRespondeLaExistenteSinGuardar() {
        tiene(SOCIO, habilitacion(3, SOCIO, TipoHabilitacion.BASICA, ENERO));

        Resultado resultado = servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.BASICA));

        assertThat(resultado.nueva()).isFalse();
        assertThat(resultado.respuesta()).isEqualTo(new HabilitacionDTO(3L, INVESTIGADOR, TipoHabilitacion.BASICA, ENERO));
        verify(habilitaciones, never()).save(any());
    }

    /** AVANZADA incluye a BASICA (A.2): pedir BASICA a quien tiene AVANZADA responde la AVANZADA. */
    @Test
    void otorgarBasicaAQuienTieneAvanzadaRespondeLaAvanzada() {
        tiene(SOCIO, habilitacion(7, SOCIO, TipoHabilitacion.AVANZADA, JUNIO));

        Resultado resultado = servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.BASICA));

        assertThat(resultado.nueva()).isFalse();
        assertThat(resultado.respuesta().tipo()).isEqualTo(TipoHabilitacion.AVANZADA);
        verify(habilitaciones, never()).save(any());
    }

    /** BASICA no incluye a AVANZADA: se crea la AVANZADA y la BASICA queda (no se toca). */
    @Test
    void otorgarAvanzadaAQuienTieneBasicaLaCrea() {
        tiene(SOCIO, habilitacion(3, SOCIO, TipoHabilitacion.BASICA, ENERO));
        guardarConId(10);

        Resultado resultado = servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.AVANZADA));

        assertThat(resultado.nueva()).isTrue();
        assertThat(resultado.respuesta())
                .isEqualTo(new HabilitacionDTO(10L, INVESTIGADOR, TipoHabilitacion.AVANZADA, AHORA));
    }

    /** Con las dos, pedir BASICA: las dos la incluyen, y se responde la primera por id. */
    @Test
    void conVariasQueLaIncluyenRespondeLaPrimeraPorId() {
        tiene(SOCIO, habilitacion(3, SOCIO, TipoHabilitacion.BASICA, ENERO),
                habilitacion(7, SOCIO, TipoHabilitacion.AVANZADA, JUNIO));

        Resultado resultado = servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.BASICA));

        assertThat(resultado.respuesta().id()).isEqualTo(3L);
    }

    /** El dominio no lo restringe: a un INACTIVO también se le otorga (R1 se controla al reservar). */
    @Test
    void aUnSocioInactivoTambienSeLeOtorga() {
        Socio inactivo = new Socio("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "Socio Inactivo", CategoriaSocio.PLENO,
                EstadoSocio.INACTIVO, true);
        tiene(inactivo);
        guardarConId(11);

        assertThat(servicio().otorgar(new HabilitacionPedido(inactivo.getId(), TipoHabilitacion.BASICA)).nueva())
                .isTrue();
    }

    @Test
    void otorgarAUnoQueNoEsSocioLanza404SinGuardar() {
        given(socios.buscarParaActualizar(NO_SOCIO)).willReturn(Optional.empty());

        assertThatThrownBy(() -> servicio().otorgar(new HabilitacionPedido(NO_SOCIO, TipoHabilitacion.BASICA)))
                .isInstanceOf(SocioNoEncontradoException.class);
        verify(habilitaciones, never()).save(any());
    }

    /** Con el bloqueo: dos pedidos iguales a la vez no crean dos filas (ver HabilitacionService.otorgar). */
    @Test
    void otorgarLeeAlSocioConElBloqueo() {
        tiene(SOCIO);
        guardarConId(9);

        servicio().otorgar(new HabilitacionPedido(INVESTIGADOR, TipoHabilitacion.BASICA));

        verify(socios).buscarParaActualizar(INVESTIGADOR);
        verify(socios, never()).findById(any());
    }
}

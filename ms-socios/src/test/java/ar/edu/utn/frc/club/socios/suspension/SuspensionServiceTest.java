package ar.edu.utn.frc.club.socios.suspension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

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

import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionPedido;

/**
 * SuspensionService con los repositorios simulados y un Clock fijo (decisión 0023, puntos 4, 6 y 9; 0012, punto 5).
 */
@ExtendWith(MockitoExtension.class)
class SuspensionServiceTest {

    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";
    private static final Socio SOCIO = new Socio(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);

    private static final Instant DESDE = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant HASTA = Instant.parse("2026-12-15T02:00:00Z");
    private static final Instant AHORA = Instant.parse("2026-11-20T00:00:00Z");

    @Mock
    private SocioRepository socios;

    @Mock
    private SuspensionRepository suspensiones;

    private SuspensionService servicioCon(Instant reloj) {
        return new SuspensionService(socios, suspensiones, Clock.fixed(reloj, ZoneOffset.UTC));
    }

    private static Suspension suspension(long id, Instant desde, Instant hasta) {
        Suspension suspension = new Suspension(SOCIO, desde, hasta);
        ReflectionTestUtils.setField(suspension, "id", id);
        return suspension;
    }

    private void tiene(Suspension... lista) {
        given(socios.existsById(PLENO)).willReturn(true);
        given(suspensiones.findBySocioIdOrderByIdAsc(PLENO)).willReturn(List.of(lista));
    }

    // Consulta

    /** Devuelve lo que trae el repositorio, en su orden (el ORDER BY id lo prueba ConsultasDeSocioIntegracionTest). */
    @Test
    void listarDeMapeaCadaSuspensionConSuVigenciaYSuLevantamiento() {
        Instant pasada = Instant.parse("2026-08-01T00:00:00Z");
        Suspension levantada = suspension(3, DESDE, HASTA);
        levantada.levantar(Instant.parse("2026-11-18T00:00:00Z"));
        tiene(suspension(1, pasada, pasada.plusSeconds(86_400)), suspension(2, DESDE, HASTA), levantada);

        assertThat(servicioCon(AHORA).listarDe(PLENO)).containsExactly(
                new SuspensionDTO(1L, pasada, pasada.plusSeconds(86_400), null, false),
                new SuspensionDTO(2L, DESDE, HASTA, null, true),
                new SuspensionDTO(3L, DESDE, HASTA, Instant.parse("2026-11-18T00:00:00Z"), false));
    }

    /** Valor límite (0012, punto 5): [desde, hasta) incluye el desde. */
    @Test
    void enElInstanteDelDesdeYaEstaVigente() {
        tiene(suspension(1, DESDE, HASTA));

        assertThat(servicioCon(DESDE).listarDe(PLENO)).extracting(SuspensionDTO::vigente).containsExactly(true);
    }

    /** Valor límite (0012, punto 5): [desde, hasta) no incluye el hasta. */
    @Test
    void enElInstanteDelHastaYaNoEstaVigente() {
        tiene(suspension(1, DESDE, HASTA));

        assertThat(servicioCon(HASTA).listarDe(PLENO)).extracting(SuspensionDTO::vigente).containsExactly(false);
    }

    @Test
    void unaQueTodaviaNoEmpezoNoEstaVigente() {
        tiene(suspension(1, DESDE, HASTA));

        assertThat(servicioCon(DESDE.minusNanos(1)).listarDe(PLENO))
                .extracting(SuspensionDTO::vigente).containsExactly(false);
    }

    @Test
    void listarDeUnSocioSinSuspensionesDevuelveUnaListaVacia() {
        tiene();

        assertThat(servicioCon(DESDE).listarDe(PLENO)).isEmpty();
    }

    /** Sin la pregunta por el socio, un sub que no es socio respondería una lista vacía en lugar de 404. */
    @Test
    void listarDeUnoQueNoEsSocioLanza404SinBuscarSusSuspensiones() {
        given(socios.existsById(NO_SOCIO)).willReturn(false);

        assertThatThrownBy(() -> servicioCon(DESDE).listarDe(NO_SOCIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO);
        verify(suspensiones, never()).findBySocioIdOrderByIdAsc(any());
    }

    // Suspensión manual (decisión 0023, punto 4)

    @Test
    void suspenderGuardaLaSuspensionDelSocioConSusFechas() {
        given(socios.findById(PLENO)).willReturn(Optional.of(SOCIO));
        given(suspensiones.save(any(Suspension.class))).willAnswer(pedido -> {
            Suspension guardada = pedido.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", 8L);
            return guardada;
        });

        SuspensionDTO creada = servicioCon(AHORA).suspender(PLENO, new SuspensionPedido(DESDE, HASTA));

        ArgumentCaptor<Suspension> guardada = ArgumentCaptor.forClass(Suspension.class);
        verify(suspensiones).save(guardada.capture());
        assertThat(guardada.getValue().getSocio()).isSameAs(SOCIO);
        assertThat(creada).isEqualTo(new SuspensionDTO(8L, DESDE, HASTA, null, true));
    }

    /** Se acepta una que ya terminó: queda como registro y nunca está vigente. */
    @Test
    void suspenderConUnaFranjaQueYaTerminoSeAceptaYNoEstaVigente() {
        Instant desde = Instant.parse("2026-01-01T00:00:00Z");
        Instant hasta = Instant.parse("2026-01-31T00:00:00Z");
        given(socios.findById(PLENO)).willReturn(Optional.of(SOCIO));
        given(suspensiones.save(any(Suspension.class))).willAnswer(pedido -> pedido.getArgument(0));

        assertThat(servicioCon(AHORA).suspender(PLENO, new SuspensionPedido(desde, hasta)).vigente()).isFalse();
    }

    @Test
    void suspenderConDesdeIgualAHastaLanza400SinGuardar() {
        assertThatThrownBy(() -> servicioCon(AHORA).suspender(PLENO, new SuspensionPedido(DESDE, DESDE)))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
        verifyNoInteractions(suspensiones);
    }

    /** Orden de la 0023, punto 9: el 400 va antes que el 404, así que la franja se controla sin buscar al socio. */
    @Test
    void suspenderAUnoQueNoEsSocioConDesdePosteriorAHastaLanza400YNo404() {
        assertThatThrownBy(() -> servicioCon(AHORA).suspender(NO_SOCIO, new SuspensionPedido(HASTA, DESDE)))
                .isInstanceOf(FranjaHorariaInvalidaException.class);
        verifyNoInteractions(socios, suspensiones);
    }

    @Test
    void suspenderAUnoQueNoEsSocioLanza404SinGuardar() {
        given(socios.findById(NO_SOCIO)).willReturn(Optional.empty());

        assertThatThrownBy(() -> servicioCon(AHORA).suspender(NO_SOCIO, new SuspensionPedido(DESDE, HASTA)))
                .isInstanceOf(SocioNoEncontradoException.class);
        verifyNoInteractions(suspensiones);
    }

    // Levantar (decisión 0023, punto 6)

    @Test
    void levantarUsaElInstanteDelClock() {
        Suspension vigente = suspension(5, DESDE, HASTA);
        given(socios.existsById(PLENO)).willReturn(true);
        given(suspensiones.findByIdAndSocioId(5L, PLENO)).willReturn(Optional.of(vigente));

        servicioCon(AHORA).levantar(PLENO, 5L);

        assertThat(vigente.getLevantadaEn()).isEqualTo(AHORA);
    }

    @Test
    void levantarDeUnoQueNoEsSocioLanza404SinBuscarLaSuspension() {
        given(socios.existsById(NO_SOCIO)).willReturn(false);

        assertThatThrownBy(() -> servicioCon(AHORA).levantar(NO_SOCIO, 5L))
                .isInstanceOf(SocioNoEncontradoException.class);
        verifyNoInteractions(suspensiones);
    }

    /** Una que no existe y una de otro socio dan lo mismo: findByIdAndSocioId no la encuentra. */
    @Test
    void levantarUnaQueNoEsDelSocioLanza404SuspensionNoEncontrada() {
        given(socios.existsById(PLENO)).willReturn(true);
        given(suspensiones.findByIdAndSocioId(99L, PLENO)).willReturn(Optional.empty());

        assertThatThrownBy(() -> servicioCon(AHORA).levantar(PLENO, 99L))
                .isInstanceOf(SuspensionNoEncontradaException.class)
                .extracting("codigo").isEqualTo("SUSPENSION_NO_ENCONTRADA");
    }
}

package ar.edu.utn.frc.club.observaciones.reasignacion;

import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.AHORA;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_A_OPERATIVO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_A_ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B_ID;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.TURNO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.enEstado;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.turnoSiguiente;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SocioNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Qué hace con cada reserva según lo que responde SelectorEquivalente (decisión 0018), con Clock fijo. La elección está
 * en SelectorEquivalenteTest; las transacciones reales, en ReasignacionPersistenciaTest.
 */
@ExtendWith(MockitoExtension.class)
class ReasignacionServiceImplTest {

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private ReservaComandos comandos;
    @Mock
    private SelectorEquivalente selector;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private AvisoService avisos;
    @Mock
    private NochePublicaService noches;
    @Mock
    private PlatformTransactionManager transacciones;

    private ReasignacionServiceImpl servicio;
    private long proximoId = 1;

    @BeforeEach
    void crearServicio() {
        servicio = servicioEn(AHORA);
    }

    private ReasignacionServiceImpl servicioEn(Instant ahora) {
        return new ReasignacionServiceImpl(consultas, comandos, selector, equipamiento, avisos, noches,
                new TransactionTemplate(transacciones), Clock.fixed(ahora, ZoneOffset.UTC));
    }

    /**
     * Una copia de lo leído al principio, con su id, y la relectura real. Reserva no tiene setter de id, y así, si el
     * servicio trabajara con lo leído en lugar de lo releído, el test fallaría.
     */
    private Reserva leidaDe(Reserva actual) {
        long id = proximoId++;
        Reserva leida = mock(Reserva.class);
        lenient().when(leida.getId()).thenReturn(id);
        lenient().when(leida.getEstado()).thenReturn(actual.getEstado());
        lenient().when(leida.getEquipoId()).thenReturn(actual.getEquipoId());
        lenient().when(leida.getObjetoId()).thenReturn(actual.getObjetoId());
        lenient().when(leida.getFranja()).thenReturn(actual.getFranja());
        lenient().when(consultas.buscarPorId(id)).thenReturn(Optional.of(actual));
        return leida;
    }

    private void hayReservas(Reserva... actuales) {
        List<Reserva> leidas = new ArrayList<>();
        for (Reserva actual : actuales) {
            leidas.add(leidaDe(actual));
        }
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(leidas);
    }

    private void elEquipoEstaRoto() {
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_ROTO);
    }

    private void hayEquivalente() {
        when(selector.elegir(any(), any())).thenReturn(Optional.of(DOBSON_B));
    }

    private void noHayEquivalente() {
        when(selector.elegir(any(), any())).thenReturn(Optional.empty());
    }

    // --- Hay equivalente ---------------------------------------------------------------------------

    /** Proceso C, paso 6: vuelve al estado que tenía, con el equipo nuevo, y se avisa. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void conEquivalenteSeReasignaYVuelveAlEstadoQueTenia(EstadoReserva estado) {
        Reserva reserva = enEstado(estado);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(estado);
        assertThat(reserva.getEquipoId()).isEqualTo(DOBSON_B_ID);
        verify(avisos).avisarSocio(reserva, "Tu reserva se reasignó al equipo Dobson 200 mm B");
        verify(comandos).guardar(reserva);
    }

    /** AvisoService no guarda (decisión 0005): se avisa antes de guardar. */
    @Test
    void avisaAntesDeGuardar() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        InOrder orden = inOrder(avisos, comandos);
        orden.verify(avisos).avisarSocio(any(), any());
        orden.verify(comandos).guardar(reserva);
    }

    @Test
    void pideElEquivalenteConElTipoDelEquipoOriginal() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(selector).elegir(any(), eq(TipoEquipo.TELESCOPIO));
    }

    /** Decisión 0008, punto 9: pasarAReacomodo sobre una de ellas daría 409. */
    @Test
    void unaQueYaEstabaPendienteSeReasignaSinVolverAPasarAReacomodo() {
        Reserva reserva = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getEquipoId()).isEqualTo(DOBSON_B_ID);
    }

    // --- No hay equivalente ------------------------------------------------------------------------

    /** Decisión 0008, punto 5: una CONFIRMADA no acepta el motivo directamente; pasa por reacomodo. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL", "REACOMODO_PENDIENTE" })
    void sinEquivalenteSeCancelaSinPenalidadYSeAvisa(EstadoReserva estado) {
        Reserva reserva = enEstado(estado);
        hayReservas(reserva);
        elEquipoEstaRoto();
        noHayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
        verify(avisos).avisarSocio(reserva, ReasignacionServiceImpl.AVISO_CANCELADA);
        verify(comandos).guardar(reserva);
    }

    // --- Si falla una consulta: REACOMODO_PENDIENTE (punto 4) ---------------------------------------

    static List<RuntimeException> fallasDeConsulta() {
        return List.of(new ServicioNoDisponibleException("ms-socios no está disponible", null),
                new NoSuchBeanDefinitionException(SociosClient.class),
                new NoSuchBeanDefinitionException(NocheConsultas.class),
                new SocioNoEncontradoException(ReasignacionDePrueba.SOCIO));
    }

    /** Nunca se reasigna sin verificar ni se cancela por falta de datos. Sin excepción: el evento responde 202 (punto 10). */
    @ParameterizedTest
    @MethodSource("fallasDeConsulta")
    void siFallaLaEleccionQuedaPendienteSinAvisoYSinExcepcion(RuntimeException falla) {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        when(selector.elegir(any(), any())).thenThrow(falla);

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
        assertThat(reserva.getEstadoAnterior()).isEqualTo(EstadoReserva.CONFIRMADA);
        verify(comandos).guardar(reserva);
        verifyNoInteractions(avisos);
    }

    @Test
    void siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        when(equipamiento.obtenerEquipo(ROTO)).thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        verifyNoInteractions(selector, avisos);
    }

    @Test
    void unaQueYaEstabaPendienteSigueAsiSiVuelveAFallar() {
        Reserva reserva = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        hayReservas(reserva);
        elEquipoEstaRoto();
        when(selector.elegir(any(), any())).thenThrow(new NoSuchBeanDefinitionException(SociosClient.class));

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(reserva.getEstadoAnterior()).isEqualTo(EstadoReserva.CONFIRMADA);
        verifyNoInteractions(avisos);
    }

    // --- El equipo volvió a estar operativo (punto 7) -----------------------------------------------

    /** Un evento atrasado no toca la reserva ni manda un aviso falso. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void siElEquipoVolvioUnaActivaNoSeToca(EstadoReserva estado) {
        Reserva reserva = enEstado(estado);
        hayReservas(reserva);
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_OPERATIVO);

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(estado);
        verifyNoInteractions(selector, avisos, comandos, transacciones);
    }

    @Test
    void siElEquipoVolvioUnaPendienteSeReintenta() {
        Reserva reserva = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        hayReservas(reserva);
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_OPERATIVO);
        when(selector.elegir(any(), any())).thenReturn(Optional.of(DOBSON_A_OPERATIVO));

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
    }

    // --- La reserva cambió mientras se consultaba (punto 6) -----------------------------------------

    private void cambioDeEstado(EstadoReserva leidoEstado, Reserva actual) {
        Reserva leida = leidaDe(actual);
        when(leida.getEstado()).thenReturn(leidoEstado);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        elEquipoEstaRoto();
    }

    /** El socio la canceló, o la cerraron, u otra corrida ya la pasó a pendiente. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CANCELADA", "FINALIZADA", "REACOMODO_PENDIENTE" })
    void siCambioElEstadoNoSeToca(EstadoReserva estadoActual) {
        Reserva actual = enEstado(estadoActual);
        cambioDeEstado(EstadoReserva.CONFIRMADA, actual);
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(actual.getEstado()).isEqualTo(estadoActual);
        verifyNoInteractions(avisos, comandos);
    }

    /** Otra corrida ya la reasignó: sigue CONFIRMADA, pero en otro equipo. */
    @Test
    void siCambioElEquipoNoSeToca() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA, DOBSON_B_ID, TURNO);
        Reserva leida = leidaDe(actual);
        when(leida.getEquipoId()).thenReturn(ROTO);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        elEquipoEstaRoto();
        noHayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        verifyNoInteractions(avisos, comandos);
    }

    /** El socio la modificó: lo verificado era para otro turno. */
    @Test
    void siCambioLaFranjaNoSeToca() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA, turnoSiguiente(TURNO));
        Reserva leida = leidaDe(actual);
        when(leida.getFranja()).thenReturn(TURNO);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(actual.getEquipoId()).isEqualTo(ROTO);
        verifyNoInteractions(avisos, comandos);
    }

    @Test
    void siYaNoExisteNoHaceNada() {
        Reserva leida = leidaDe(enEstado(EstadoReserva.CONFIRMADA));
        when(consultas.buscarPorId(leida.getId())).thenReturn(Optional.empty());
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        verifyNoInteractions(avisos, comandos);
    }

    /** La consulta duró tanto que el turno empezó en el medio: esa cancelación es de la reevaluación. */
    @Test
    void siElTurnoEmpezoMientrasSeConsultabaNoSeToca() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(actual);
        elEquipoEstaRoto();
        hayEquivalente();

        servicioEn(TURNO.inicio()).procesarEquipoNoOperativo(ROTO);

        assertThat(actual.getEquipoId()).isEqualTo(ROTO);
        verifyNoInteractions(avisos, comandos);
    }

    // --- Varias reservas y quitarEquipo (punto 9) ---------------------------------------------------

    @Test
    void cadaReservaTieneSuPropiaTransaccionYQuitarEquipoVaUnaVezAlFinal() {
        Reserva primera = enEstado(EstadoReserva.CONFIRMADA);
        Reserva segunda = enEstado(EstadoReserva.CONDICIONAL, turnoSiguiente(TURNO));
        hayReservas(primera, segunda);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(transacciones, times(2)).getTransaction(any());
        verify(transacciones, times(2)).commit(any());
        InOrder orden = inOrder(comandos, noches);
        orden.verify(comandos).guardar(primera);
        orden.verify(comandos).guardar(segunda);
        orden.verify(noches).quitarEquipo(ROTO);
    }

    /** Un equipo sin reservas puede estar en una noche: R20 se aplica igual. */
    @Test
    void sinReservasLlamaIgualAQuitarEquipo() {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(noches).quitarEquipo(ROTO);
        verifyNoInteractions(selector, avisos, comandos, equipamiento);
    }

    /** Lo ya procesado queda guardado, y la excepción sale para que el endpoint responda 5xx. */
    @Test
    void siFallaQuitarEquipoLaExcepcionSaleYLoProcesadoQuedaConfirmado() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();
        IllegalStateException r20 = new IllegalStateException("R20 no implementada");
        doThrow(r20).when(noches).quitarEquipo(ROTO);

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isSameAs(r20);

        verify(transacciones).commit(any());
        verify(transacciones, never()).rollback(any());
        verify(comandos).guardar(reserva);
    }

    @Test
    void siFaltaElBeanDeQuitarEquipoLaExcepcionSale() {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());
        doThrow(new NoSuchBeanDefinitionException(NochePublicaService.class)).when(noches).quitarEquipo(ROTO);

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO))
                .isInstanceOf(NoSuchBeanDefinitionException.class);
    }

    /** No es una falla de consulta: se deshace solo esa, siguen las demás y quitarEquipo, y al final responde 5xx. */
    @Test
    void siFallaElGuardadoDeUnaSeDeshaceEsaYSigueConTodoPeroAlFinalSaleUnaExcepcion() {
        Reserva falla = enEstado(EstadoReserva.CONFIRMADA);
        Reserva siguiente = enEstado(EstadoReserva.CONFIRMADA, turnoSiguiente(TURNO));
        hayReservas(falla, siguiente);
        elEquipoEstaRoto();
        hayEquivalente();
        when(comandos.guardar(falla)).thenThrow(new IllegalStateException("Se cayó la base"));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("equipo " + ROTO);

        verify(transacciones).rollback(any());
        verify(comandos).guardar(siguiente);
        verify(noches).quitarEquipo(ROTO);
    }

    // --- reintentar (punto 11) ----------------------------------------------------------------------

    @Test
    void reintentarReasignaUnaPendienteYNoLlamaAQuitarEquipo() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.reintentar(leidaDe(actual));

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(actual.getEquipoId()).isEqualTo(DOBSON_B_ID);
        verifyNoInteractions(noches);
    }

    @Test
    void reintentarCancelaSiYaNoHayEquivalente() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        elEquipoEstaRoto();
        noHayEquivalente();

        servicio.reintentar(leidaDe(actual));

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(actual.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
    }

    @Test
    void reintentarConUnaConsultaQueFallaSigueSinLanzarNada() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        Reserva leida = leidaDe(actual);
        elEquipoEstaRoto();
        when(selector.elegir(any(), any())).thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", null));

        assertThatNoException().isThrownBy(() -> servicio.reintentar(leida));

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        verifyNoInteractions(avisos);
    }

    /** Borde: justo en el inicio ya no es futura, igual que "futura" en la decisión 0008, punto 3. */
    @Test
    void reintentarJustoEnElInicioDelTurnoNoHaceNada() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);

        servicioEn(TURNO.inicio()).reintentar(leidaDe(actual));

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        verifyNoInteractions(equipamiento, selector, comandos);
    }

    @Test
    void reintentarUnSegundoAntesDelInicioTodaviaActua() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        elEquipoEstaRoto();
        hayEquivalente();

        servicioEn(TURNO.inicio().minus(Duration.ofSeconds(1))).reintentar(leidaDe(actual));

        assertThat(actual.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }
}

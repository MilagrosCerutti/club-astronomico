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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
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
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;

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
    @Mock
    private EntityManager entityManager;

    private ReasignacionServiceImpl servicio;
    private long proximoId = 1;

    @BeforeEach
    void crearServicio() {
        servicio = servicioEn(AHORA);
    }

    private ReasignacionServiceImpl servicioEn(Instant ahora) {
        return new ReasignacionServiceImpl(consultas, comandos, selector, equipamiento, avisos, noches,
                new TransactionTemplate(transacciones), entityManager, Clock.fixed(ahora, ZoneOffset.UTC));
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

    /**
     * Decisión 0027, punto 2: el conflicto de versión salta en el flush, antes del aviso. El aviso se registra
     * después en la entidad que sigue JPA, y lo guarda el commit.
     */
    @Test
    void guardaYEscribeAntesDeAvisar() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        InOrder orden = inOrder(comandos, entityManager, avisos);
        orden.verify(comandos).guardar(reserva);
        orden.verify(entityManager).flush();
        orden.verify(avisos).avisarSocio(reserva, "Tu reserva se reasignó al equipo Dobson 200 mm B");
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

    /**
     * La reserva queda pendiente (punto 7). Desde la decisión 0029, el evento además termina en 5xx: la misma consulta
     * falla antes de quitarEquipo, y sin el dato no se quita el equipo de sus noches.
     */
    @Test
    void siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        when(equipamiento.obtenerEquipo(ROTO)).thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO))
                .isInstanceOf(ServicioNoDisponibleException.class);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        verify(comandos).guardar(reserva);
        verifyNoInteractions(selector, avisos, noches);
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
        verifyNoInteractions(selector, avisos, comandos, transacciones, noches);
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
        elEquipoEstaRoto();

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(noches).quitarEquipo(ROTO);
        verifyNoInteractions(selector, avisos, comandos);
    }

    /** Lo ya procesado queda guardado, y la excepción sale para que el endpoint responda 5xx. */
    @Test
    void siFallaQuitarEquipoLaExcepcionSaleYLoProcesadoQuedaConfirmado() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();
        IllegalStateException fallaDeNoche = new IllegalStateException("falla simulada de quitarEquipo");
        doThrow(fallaDeNoche).when(noches).quitarEquipo(ROTO);

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isSameAs(fallaDeNoche);

        verify(transacciones).commit(any());
        verify(transacciones, never()).rollback(any());
        verify(comandos).guardar(reserva);
    }

    @Test
    void siFaltaElBeanDeQuitarEquipoLaExcepcionSale() {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());
        elEquipoEstaRoto();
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

    // --- Evento atrasado: R20 solo si el equipo sigue sin estar operativo (decisión 0029) -------------

    /** Los dos estados no operativos de A.2 aplican R20. */
    @ParameterizedTest
    @EnumSource(value = EstadoEquipo.class, names = { "FUERA_DE_SERVICIO", "EN_MANTENIMIENTO" })
    void siElEquipoSigueSinEstarOperativoSeQuitaDeSusNoches(EstadoEquipo estado) {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(ReasignacionDePrueba.equipo(ROTO, "Dobson 200 mm A", estado));

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(noches).quitarEquipo(ROTO);
    }

    /** El evento llega cuando el equipo ya está reparado: la noche no pierde el equipo, y responde 202. */
    @Test
    void siElEquipoVolvioNoSeQuitaDeSusNochesNiLanza() {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_OPERATIVO);

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));

        verifyNoInteractions(noches);
    }

    /** Sin el dato no se quita (no tiene vuelta atrás): la excepción sale y ms-equipamiento reintenta. */
    @Test
    void siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale() {
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of());
        ServicioNoDisponibleException caida = new ServicioNoDisponibleException("ms-equipamiento no está disponible", null);
        when(equipamiento.obtenerEquipo(ROTO)).thenThrow(caida);

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isSameAs(caida);

        verifyNoInteractions(noches);
    }

    /** La consulta va después de las reservas, justo antes de quitarEquipo: es el estado más actual. */
    @Test
    void elEstadoSeConsultaDespuesDeLasReservasYAntesDeQuitarEquipo() {
        Reserva reserva = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(reserva);
        elEquipoEstaRoto();
        hayEquivalente();

        servicio.procesarEquipoNoOperativo(ROTO);

        InOrder orden = inOrder(comandos, equipamiento, noches);
        orden.verify(comandos).guardar(reserva);
        orden.verify(equipamiento).obtenerEquipo(ROTO);
        orden.verify(noches).quitarEquipo(ROTO);
    }

    /** Si además una reserva falló, la excepción sale igual aunque el equipo haya vuelto. */
    @Test
    void siUnaReservaFallaYElEquipoVolvioNoSeQuitaPeroLaExcepcionSale() {
        Reserva pendiente = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        hayReservas(pendiente);
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_OPERATIVO);
        hayEquivalente();
        when(comandos.guardar(pendiente)).thenThrow(new IllegalStateException("Se cayó la base"));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("equipo " + ROTO);

        verifyNoInteractions(noches);
    }

    // --- Conflicto de versión con otra corrida (decisión 0027) --------------------------------------

    /**
     * La otra corrida (la reevaluación o el evento) confirma entre la relectura de aplicar y el flush: el flush choca
     * por @Version. relectura es lo que devuelve buscarPorId después del choque.
     */
    private Reserva chocaAlEscribirYDespuesQueda(Optional<Reserva> relectura) {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA);
        Reserva leida = leidaDe(actual);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        when(consultas.buscarPorId(leida.getId())).thenReturn(Optional.of(actual), relectura);
        elEquipoEstaRoto();
        hayEquivalente();
        doThrow(new OptimisticLockException("La cambió otra corrida")).when(entityManager).flush();
        return leida;
    }

    private static Reserva reasignadaAlDobsonB() {
        return enEstado(EstadoReserva.CONFIRMADA, DOBSON_B_ID, TURNO);
    }

    /** El conflicto salta antes del aviso: no queda un aviso, ni su línea en el log, de algo que no se guardó. */
    @Test
    void siElFlushChocaNoSeAvisa() {
        chocaAlEscribirYDespuesQueda(Optional.of(reasignadaAlDobsonB()));

        servicio.procesarEquipoNoOperativo(ROTO);

        verify(avisos, never()).avisarSocio(any(), any());
        verify(transacciones).rollback(any());
    }

    /** El caso del documento 08, sección 17: la otra corrida ya la reasignó. Sin excepción, el evento responde 202. */
    @Test
    void siLaOtraCorridaYaLaReasignoNoEsUnaFalla() {
        chocaAlEscribirYDespuesQueda(Optional.of(reasignadaAlDobsonB()));

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));

        verify(noches).quitarEquipo(ROTO);
    }

    /** REACOMODO_PENDIENTE en el mismo equipo: la retoma la reevaluación (decisión 0018, punto 10). */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CANCELADA", "FINALIZADA", "REACOMODO_PENDIENTE" })
    void siLaOtraCorridaLaDejoEnUnEstadoQueNoNecesitaElEventoNoEsUnaFalla(EstadoReserva estado) {
        chocaAlEscribirYDespuesQueda(Optional.of(enEstado(estado)));

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));
    }

    /** El turno empezó mientras tanto: ya no es de la reasignación (R16; decisión 0018, punto 11). */
    @Test
    void siElTurnoYaEmpezoNoEsUnaFalla() {
        FranjaHoraria empezada = new FranjaHoraria(AHORA.minus(Duration.ofMinutes(30)), AHORA.plus(Duration.ofMinutes(30)));
        chocaAlEscribirYDespuesQueda(Optional.of(enEstado(EstadoReserva.CONFIRMADA, ROTO, empezada)));

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));
    }

    @Test
    void siYaNoExisteNoEsUnaFalla() {
        chocaAlEscribirYDespuesQueda(Optional.empty());

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));
    }

    /** Lo cambió otra cosa (por ejemplo, el socio) y sigue esperando este evento: 5xx, como pide la 0018, punto 9. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void siSigueEnElEquipoSinResolverSigueSiendoUnaFalla(EstadoReserva estado) {
        chocaAlEscribirYDespuesQueda(Optional.of(enEstado(estado)));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("equipo " + ROTO);

        verify(noches).quitarEquipo(ROTO);
        verify(avisos, never()).avisarSocio(any(), any());
    }

    /** Si no se puede releer, no se sabe si la resolvió otra corrida: es una falla. */
    @Test
    void siLaRelecturaFallaSigueSiendoUnaFalla() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA);
        Reserva leida = leidaDe(actual);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        when(consultas.buscarPorId(leida.getId())).thenReturn(Optional.of(actual))
                .thenThrow(new IllegalStateException("Se cayó la base"));
        elEquipoEstaRoto();
        hayEquivalente();
        doThrow(new OptimisticLockException("La cambió otra corrida")).when(entityManager).flush();

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("equipo " + ROTO);
    }

    /** Solo un conflicto de versión hace releer: cualquier otra falla al guardar sigue igual que antes. */
    @Test
    void otraFallaAlGuardarNoRelee() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA);
        hayReservas(actual);
        elEquipoEstaRoto();
        hayEquivalente();
        when(comandos.guardar(actual)).thenThrow(new IllegalStateException("Se cayó la base"));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class);

        verify(consultas, times(1)).buscarPorId(any());
    }

    /** El commit también puede detectar el conflicto, con la excepción de Spring: se trata igual. */
    @Test
    void elConflictoQueDetectaElCommitTambienSeRelee() {
        Reserva actual = enEstado(EstadoReserva.CONFIRMADA);
        Reserva leida = leidaDe(actual);
        when(consultas.futurasActivasDeEquipo(ROTO)).thenReturn(List.of(leida));
        when(consultas.buscarPorId(leida.getId())).thenReturn(Optional.of(actual), Optional.of(reasignadaAlDobsonB()));
        elEquipoEstaRoto();
        hayEquivalente();
        doThrow(new ObjectOptimisticLockingFailureException(Reserva.class, leida.getId())).when(transacciones).commit(any());

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));
    }

    /**
     * El flush lanza la excepción de JPA, y se traduce a la de Spring: es la que atrapan procesarEquipoNoOperativo y la
     * reevaluación de D al llamar a reintentar (decisión 0020).
     */
    @Test
    void elConflictoDelFlushSaleComoElDeSpring() {
        Reserva actual = enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        Reserva leida = leidaDe(actual);
        elEquipoEstaRoto();
        hayEquivalente();
        doThrow(new OptimisticLockException("La cambió otra corrida")).when(entityManager).flush();

        assertThatThrownBy(() -> servicio.reintentar(leida)).isInstanceOf(OptimisticLockingFailureException.class);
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

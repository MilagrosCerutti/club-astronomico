package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba;

/** La orquestación de una pasada: el orden, una consulta por equipo, el reintento y que un error no corte el resto. */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class ReevaluacionServiceTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private ReevaluadorReserva reevaluador;
    @Mock
    private ReasignacionService reasignacion;
    @Mock
    private CierreService cierre;
    @Mock
    private NochePublicaService noches;
    @Captor
    private ArgumentCaptor<Map<Long, Equipo>> operativos;

    private ReevaluacionService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new ReevaluacionService(consultas, equipamiento, reevaluador, Clock.fixed(AHORA, ZoneOffset.UTC),
                cierre, reasignacion, noches);
    }

    private static Equipo equipo(Long id, EstadoEquipo estado) {
        return new Equipo(id, "Equipo " + id, TipoEquipo.TELESCOPIO, estado, Aptitud.AMBAS, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0);
    }

    private static ServicioNoDisponibleException caido() {
        return new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException());
    }

    private static IllegalStateException falla() {
        return new IllegalStateException("Falla de prueba");
    }

    private void hay(List<Long> equipos, List<Long> reservas) {
        when(consultas.equiposConReservasFuturas(AHORA)).thenReturn(equipos);
        when(consultas.futurasActivas(AHORA)).thenReturn(reservas);
    }

    /** Los pasos que no se cortan nunca: lo que tiene que ocurrir aunque antes haya fallado otra cosa. */
    private void cierreYNochesSeEjecutaron() {
        verify(cierre).cerrarAutomaticamente(AHORA);
        verify(noches).evaluarNochesProximas();
        verify(noches).finalizarNochesTerminadas();
    }

    // --- Orden de la pasada (decisión 0017, punto 2) ----------------------------------------------

    @Test
    void cadaPasoCorreEnOrdenYConElMismoAhora() {
        when(consultas.reacomodosEmpezados(AHORA)).thenReturn(List.of(20L));
        hay(List.of(3L), List.of(10L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.OPERATIVO));

        servicio.ejecutar();

        InOrder orden = inOrder(reevaluador, equipamiento, cierre, noches);
        orden.verify(reevaluador).cancelarReacomodoVencido(20L);
        orden.verify(equipamiento).obtenerEquipo(3L);
        orden.verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        orden.verify(cierre).cerrarAutomaticamente(AHORA);
        orden.verify(noches).evaluarNochesProximas();
        orden.verify(noches).finalizarNochesTerminadas();
    }

    /** Las reservas se listan después de reasignar, para reevaluarlas como quedaron. */
    @Test
    void primeroLaReasignacionYDespuesLasReservas() {
        hay(List.of(3L), List.of(10L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));

        servicio.ejecutar();

        InOrder orden = inOrder(reasignacion, consultas, reevaluador);
        orden.verify(reasignacion).procesarEquipoNoOperativo(3L);
        orden.verify(consultas).futurasActivas(AHORA);
        orden.verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
    }

    /** Proceso B, paso 7: la pasada no decide nada de las noches, solo las invoca. */
    @Test
    void sinReservasIgualCierraYRevisaLasNoches() {
        servicio.ejecutar();

        verify(equipamiento, never()).obtenerEquipo(any());
        verify(reevaluador, never()).reevaluar(any(), any(), any());
        verify(reevaluador, never()).cancelarReacomodoVencido(any());
        cierreYNochesSeEjecutaron();
    }

    // --- Reintento de los reacomodos (proceso B, paso 1) -----------------------------------------

    /**
     * Red de seguridad: se reintenta acá, fuera de toda transacción de D, porque B abre la suya y relee
     * la reserva (decisión 0018, punto 6). Los pasos 2 a 4 no se le aplican.
     */
    @Test
    void unaReservaEnReacomodoSeReintentaSinPasarPorElReevaluador() {
        hay(List.of(), List.of(10L));
        Reserva enReacomodo = ReservasDePrueba.enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        when(consultas.buscarPorId(10L)).thenReturn(Optional.of(enReacomodo));

        servicio.ejecutar();

        verify(reasignacion).reintentar(enReacomodo);
        verify(reevaluador, never()).reevaluar(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void unaReservaQueNoEstaEnReacomodoVaAlReevaluadorYNoSeReintenta(EstadoReserva estado) {
        hay(List.of(), List.of(10L));
        when(consultas.buscarPorId(10L)).thenReturn(Optional.of(ReservasDePrueba.enEstado(estado)));

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        verify(reasignacion, never()).reintentar(any());
    }

    /** Si no se encuentra, el reevaluador decide: también lee la reserva y no hace nada. */
    @Test
    void unaReservaQueYaNoExisteVaAlReevaluador() {
        hay(List.of(), List.of(10L));
        when(consultas.buscarPorId(10L)).thenReturn(Optional.empty());

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        verify(reasignacion, never()).reintentar(any());
    }

    /** ms-socios caído, por ejemplo: el reintento falla y se sigue con las demás. */
    @Test
    void unaFallaDelReintentoNoCortaLasDemas(CapturedOutput salida) {
        hay(List.of(), List.of(10L, 11L));
        when(consultas.buscarPorId(10L)).thenReturn(Optional.of(ReservasDePrueba.enEstado(EstadoReserva.REACOMODO_PENDIENTE)));
        doThrow(falla()).when(reasignacion).reintentar(any());

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(11L), any(), eq(AHORA));
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("La reserva 10 queda como estaba");
    }

    // --- Equipos (proceso B, paso 1) --------------------------------------------------------------

    @Test
    void cadaReservaSeReevaluaConLosEquiposOperativos() {
        hay(List.of(3L), List.of(10L, 11L));
        Equipo operativo = equipo(3L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenReturn(operativo);

        servicio.ejecutar();

        verify(reevaluador).reevaluar(10L, Map.of(3L, operativo), AHORA);
        verify(reevaluador).reevaluar(11L, Map.of(3L, operativo), AHORA);
        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
    }

    /** consultas devuelve cada equipo una sola vez: dos reservas del mismo equipo hacen una sola llamada remota. */
    @Test
    void consultaUnaSolaVezPorEquipo() {
        hay(List.of(3L, 4L), List.of(10L, 11L, 12L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.OPERATIVO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(4L, EstadoEquipo.OPERATIVO));

        servicio.ejecutar();

        verify(equipamiento, times(1)).obtenerEquipo(3L);
        verify(equipamiento, times(1)).obtenerEquipo(4L);
    }

    /** Red de seguridad del proceso C: tanto FUERA_DE_SERVICIO como EN_MANTENIMIENTO. */
    @Test
    void unEquipoNoOperativoDisparaLaReasignacionYNoQuedaEntreLosOperativos() {
        hay(List.of(3L, 4L), List.of(10L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(4L, EstadoEquipo.EN_MANTENIMIENTO));

        servicio.ejecutar();

        verify(reasignacion).procesarEquipoNoOperativo(3L);
        verify(reasignacion).procesarEquipoNoOperativo(4L);
        verify(reevaluador).reevaluar(eq(10L), operativos.capture(), eq(AHORA));
        assertThat(operativos.getValue()).isEmpty();
    }

    // --- Un error no corta el resto ---------------------------------------------------------------

    /** Dominio §8: se sigue con el último estado conocido, sin reasignar, y la tarea sigue con los demás. */
    @Test
    void siMsEquipamientoNoRespondePorUnEquipoNoReasignaYSigueConLosDemas(CapturedOutput salida) {
        hay(List.of(3L, 4L), List.of(10L));
        Equipo otro = equipo(4L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenThrow(caido());
        when(equipamiento.obtenerEquipo(4L)).thenReturn(otro);

        servicio.ejecutar();

        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
        verify(reevaluador).reevaluar(10L, Map.of(4L, otro), AHORA);
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("No se pudo revisar el equipo 3: sus reservas quedan como estaban")
                .doesNotContain("No se terminó de procesar el equipo 3");
    }

    /**
     * Las tres causas por las que procesarEquipoNoOperativo lanza. Los mensajes copian los de ReasignacionServiceImpl (B)
     * y NochePublicaServiceImpl (A) solo para que se lea qué caso es: el WARN no depende de ellos.
     */
    static Stream<Arguments> fallasDeLaReasignacion() {
        return Stream.of(
                Arguments.of("falló una reserva",
                        new IllegalStateException("No se pudieron procesar todas las reservas del equipo 3")),
                Arguments.of("falló la consulta final de la 0029", caido()),
                Arguments.of("falló quitarEquipo",
                        new IllegalStateException("No se pudo quitar el equipo 3 de todas sus noches")));
    }

    /**
     * Documento 12, sección 4: algunas reservas pudieron quedar guardadas, así que el WARN no dice que quedaron como
     * estaban. Documento 15: tampoco dice "todas las reservas" ni promete el reintento de procesarEquipoNoOperativo,
     * porque no es cierto en las tres causas. La causa queda en el log, con la excepción.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("fallasDeLaReasignacion")
    void unaFallaDeLaReasignacionNoCortaLaPasada(String caso, RuntimeException causa, CapturedOutput salida) {
        hay(List.of(3L, 4L), List.of(10L));
        Equipo otro = equipo(4L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(otro);
        doThrow(causa).when(reasignacion).procesarEquipoNoOperativo(3L);

        servicio.ejecutar();

        verify(reevaluador).reevaluar(10L, Map.of(4L, otro), AHORA);
        cierreYNochesSeEjecutaron();
        assertThat(lineaCon(salida, "No se terminó de procesar el equipo 3")).contains("WARN")
                .contains("lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar "
                        + "en las pasadas siguientes");
        assertThat(salida).contains(causa.getMessage())
                .doesNotContain("quedan como estaban")
                .doesNotContain("se vuelve a intentar en la pasada siguiente");
    }

    /** Un error en una reserva no puede cortar toda la pasada, y queda en el log. */
    @Test
    void unErrorEnUnaReservaNoCortaLasDemas(CapturedOutput salida) {
        hay(List.of(), List.of(10L, 11L, 12L));
        doThrow(falla()).when(reevaluador).reevaluar(eq(11L), any(), any());

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        verify(reevaluador).reevaluar(eq(12L), any(), eq(AHORA));
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("La reserva 11 queda como estaba").contains("Falla de prueba");
    }

    private static String lineaCon(CapturedOutput salida, String texto) {
        return salida.getOut().lines().filter(linea -> linea.contains(texto)).findFirst().orElseThrow();
    }

    /** Decisión 0020, punto 5: un conflicto de versión no es un error. Nivel info, con el id y sin stack trace; la pasada sigue. */
    @Test
    void unConflictoDeVersionSeRegistraComoInfoSinStackTraceYLaPasadaSigue(CapturedOutput salida) {
        hay(List.of(), List.of(10L, 11L, 12L));
        doThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 11L))
                .when(reevaluador).reevaluar(eq(11L), any(), any());

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(12L), any(), eq(AHORA));
        cierreYNochesSeEjecutaron();
        assertThat(lineaCon(salida, "La reserva 11 cambió mientras se reevaluaba")).contains("INFO");
        assertThat(salida.getOut()).doesNotContain("ObjectOptimisticLockingFailureException");
    }

    @Test
    void unConflictoAlCancelarUnReacomodoVencidoTambienEsInfoYSigue(CapturedOutput salida) {
        when(consultas.reacomodosEmpezados(AHORA)).thenReturn(List.of(20L, 21L));
        doThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 20L))
                .when(reevaluador).cancelarReacomodoVencido(20L);

        servicio.ejecutar();

        verify(reevaluador).cancelarReacomodoVencido(21L);
        assertThat(lineaCon(salida, "La reserva 20 cambió mientras se reevaluaba")).contains("INFO");
        assertThat(salida.getOut()).doesNotContain("ObjectOptimisticLockingFailureException");
    }

    @Test
    void unErrorEnUnReacomodoVencidoNoCortaLosDemas(CapturedOutput salida) {
        when(consultas.reacomodosEmpezados(AHORA)).thenReturn(List.of(20L, 21L));
        doThrow(falla()).when(reevaluador).cancelarReacomodoVencido(20L);

        servicio.ejecutar();

        verify(reevaluador).cancelarReacomodoVencido(21L);
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("La reserva 20 queda como estaba");
    }

    /** Por ejemplo, la base no responde: se intentan igual los pasos siguientes. */
    @Test
    void siNoSePuedenListarLosReacomodosSigueConLasReservas(CapturedOutput salida) {
        when(consultas.reacomodosEmpezados(AHORA)).thenThrow(falla());
        hay(List.of(), List.of(10L));

        servicio.ejecutar();

        verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("No se pudo cancelar los reacomodos vencidos");
    }

    /**
     * Decisión 0017, punto 2: los equipos y las reservas futuras son pasos separados. Sin la lista de equipos, operativos
     * llega vacío: la CONFIRMADA va al reevaluador sin su equipo y no se evalúa (ReevaluadorReservaTest,
     * siElEquipoNoFiguraOperativoLaReservaNoSeToca), y la pendiente se reintenta igual.
     */
    @Test
    void siNoSePuedenListarLosEquiposIgualReintentaLasPendientes(CapturedOutput salida) {
        when(consultas.equiposConReservasFuturas(AHORA)).thenThrow(falla());
        when(consultas.futurasActivas(AHORA)).thenReturn(List.of(10L, 11L));
        Reserva pendiente = ReservasDePrueba.enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        when(consultas.buscarPorId(10L)).thenReturn(Optional.of(pendiente));
        when(consultas.buscarPorId(11L)).thenReturn(Optional.of(ReservasDePrueba.enEstado(EstadoReserva.CONFIRMADA)));

        servicio.ejecutar();

        verify(reasignacion).reintentar(pendiente);
        verify(reevaluador).reevaluar(11L, Map.of(), AHORA);
        verify(equipamiento, never()).obtenerEquipo(any());
        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("No se pudo revisar los equipos en esta reevaluación")
                .doesNotContain("No se pudo reevaluar las reservas futuras");
    }

    @Test
    void siNoSePuedenListarLasReservasIgualCierraYRevisaLasNoches(CapturedOutput salida) {
        when(consultas.futurasActivas(AHORA)).thenThrow(falla());

        servicio.ejecutar();

        cierreYNochesSeEjecutaron();
        assertThat(salida).contains("No se pudo reevaluar las reservas futuras");
    }

    /** El cierre atrapa los errores de cada reserva, pero su consulta inicial puede fallar, por ejemplo sin base. */
    @Test
    void unaFallaDelCierreNoImpideLasNoches(CapturedOutput salida) {
        doThrow(falla()).when(cierre).cerrarAutomaticamente(AHORA);

        servicio.ejecutar();

        verify(noches).evaluarNochesProximas();
        verify(noches).finalizarNochesTerminadas();
        assertThat(salida).contains("No se pudo cerrar automáticamente");
    }

    /** Es lo que pasa hoy sin el perfil fake: el proxy de @Lazy no encuentra el bean (decisión 0017, punto 11). */
    @Test
    void unaFallaAlEvaluarLasNochesNoImpideFinalizarlas(CapturedOutput salida) {
        doThrow(falla()).when(noches).evaluarNochesProximas();

        servicio.ejecutar();

        verify(noches).finalizarNochesTerminadas();
        assertThat(salida).contains("No se pudo evaluar las noches próximas");
    }

    @Test
    void unaFallaAlFinalizarLasNochesNoSaleDeLaPasada(CapturedOutput salida) {
        doThrow(falla()).when(noches).finalizarNochesTerminadas();

        servicio.ejecutar();

        assertThat(salida).contains("No se pudo finalizar las noches terminadas");
    }

    // --- Una línea por cada reserva que cerró el cierre automático (criterio V7, documento 10, 4.4) ----

    private static final String CERRADA = "cerrada automáticamente, sin horas ni inasistencia";

    /** Las entidades de prueba no pasan por la base, así que no tienen id: se lo pone el test, como en NocheServiceConsultasTest. */
    private static Reserva conId(Reserva reserva, long id) {
        ReflectionTestUtils.setField(reserva, "id", id);
        return reserva;
    }

    private static Reserva confirmada(long id) {
        return conId(ReservasDePrueba.enEstado(EstadoReserva.CONFIRMADA), id);
    }

    private static Reserva cerradaAutomaticamente(long id) {
        Reserva reserva = confirmada(id);
        reserva.finalizarAutomaticamente();
        return reserva;
    }

    /** 30 la cerró el cierre automático; 31 terminó hace menos de 24 h y sigue pendiente. */
    @Test
    void registraConInfoCadaReservaQueElCierreAutomaticoFinalizo(CapturedOutput salida) {
        when(consultas.pendientesDeCierre(AHORA)).thenReturn(List.of(confirmada(30L), confirmada(31L)));
        when(consultas.buscarPorId(30L)).thenReturn(Optional.of(cerradaAutomaticamente(30L)));
        when(consultas.buscarPorId(31L)).thenReturn(Optional.of(confirmada(31L)));

        servicio.ejecutar();

        assertThat(lineaCon(salida, "Reserva 30 " + CERRADA)).contains("INFO");
        assertThat(salida.getOut()).doesNotContain("Reserva 31 " + CERRADA);
    }

    /** Se lista antes de cerrar y se relee después, con el mismo ahora de la pasada; el cierre recibe ese ahora sin cambios. */
    @Test
    void listaLasTerminadasAntesDelCierreYLasReleeDespues() {
        when(consultas.pendientesDeCierre(AHORA)).thenReturn(List.of(confirmada(30L)));
        when(consultas.buscarPorId(30L)).thenReturn(Optional.of(cerradaAutomaticamente(30L)));

        servicio.ejecutar();

        InOrder orden = inOrder(consultas, cierre);
        orden.verify(consultas).pendientesDeCierre(AHORA);
        orden.verify(cierre).cerrarAutomaticamente(AHORA);
        orden.verify(consultas).buscarPorId(30L);
    }

    /** La cerró el instructor en el medio (FINALIZADA sin el indicador): no es un cierre automático. */
    @Test
    void unaReservaFinalizadaPorElInstructorNoSeRegistraComoAutomatica(CapturedOutput salida) {
        Reserva cerradaPorInstructor = confirmada(30L);
        cerradaPorInstructor.finalizar(true, 2.0);
        when(consultas.pendientesDeCierre(AHORA)).thenReturn(List.of(confirmada(30L)));
        when(consultas.buscarPorId(30L)).thenReturn(Optional.of(cerradaPorInstructor));

        servicio.ejecutar();

        assertThat(salida.getOut()).doesNotContain(CERRADA);
    }

    /** El registro es solo para el log: si no se puede listar, el cierre corre igual y no se informa como falla del cierre. */
    @Test
    void siNoSePuedenListarLasTerminadasElCierreCorreIgual(CapturedOutput salida) {
        when(consultas.pendientesDeCierre(AHORA)).thenThrow(falla());

        servicio.ejecutar();

        cierreYNochesSeEjecutaron();
        verify(consultas, never()).buscarPorId(any());
        assertThat(salida).contains("No se pudieron listar las reservas terminadas");
        assertThat(salida.getOut()).doesNotContain("No se pudo cerrar automáticamente");
    }

    @Test
    void siFallaLaRelecturaDeUnaSigueConLasDemasYNoInformaUnaFallaDelCierre(CapturedOutput salida) {
        when(consultas.pendientesDeCierre(AHORA)).thenReturn(List.of(confirmada(30L), confirmada(31L)));
        when(consultas.buscarPorId(30L)).thenThrow(falla());
        when(consultas.buscarPorId(31L)).thenReturn(Optional.of(cerradaAutomaticamente(31L)));

        servicio.ejecutar();

        assertThat(salida).contains("No se pudo comprobar si la reserva 30 se cerró automáticamente");
        assertThat(lineaCon(salida, "Reserva 31 " + CERRADA)).contains("INFO");
        assertThat(salida.getOut()).doesNotContain("No se pudo cerrar automáticamente");
        verify(noches).evaluarNochesProximas();
    }

    /** Si el cierre falla, no se relee nada: ninguna reserva se informa como cerrada. */
    @Test
    void siElCierreFallaNoSeRegistraNingunaComoCerrada(CapturedOutput salida) {
        when(consultas.pendientesDeCierre(AHORA)).thenReturn(List.of(confirmada(30L)));
        doThrow(falla()).when(cierre).cerrarAutomaticamente(AHORA);

        servicio.ejecutar();

        verify(consultas, never()).buscarPorId(any());
        assertThat(salida.getOut()).doesNotContain(CERRADA);
        assertThat(salida).contains("No se pudo cerrar automáticamente");
    }
}

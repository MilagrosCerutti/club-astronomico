package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cierre.dto.CierrePedido;
import ar.edu.utn.frc.club.observaciones.cierre.dto.DanioPedido;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SocioNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * R15, C.3 y el orden de la decisión 0015, punto 5, con Clock fijo. Que un fallo no cambie nada en la base se prueba
 * contra PostgreSQL en CierreSesionPersistenciaTest. Sin AvisoService ni ReasignacionService: esta clase no los recibe.
 */
@ExtendWith(MockitoExtension.class)
class CierreSesionServiceTest {

    private static final Long ID = 42L;
    private static final Long EQUIPO = CierreDePrueba.EQUIPO;
    private static final String DUENIO = CierreDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";

    /** Un turno de 2 h, de 02:00 a 04:00. */
    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant FIN = INICIO.plus(Duration.ofHours(2));
    private static final FranjaHoraria TURNO = new FranjaHoraria(INICIO, FIN);
    private static final Instant ULTIMO_INSTANTE = FIN.plus(Duration.ofHours(24));
    private static final Instant DENTRO = FIN.plus(Duration.ofHours(1));
    private static final Instant FUERA = ULTIMO_INSTANTE.plusSeconds(1);

    private static final CierrePedido ASISTIO = new CierrePedido(true, 1.5, null);
    private static final CierrePedido NO_ASISTIO = new CierrePedido(false, null, null);
    private static final DanioPedido DANIO = new DanioPedido("El enfocador quedó trabado");

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private ReservaComandos comandos;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private SociosClient socios;

    private CierreSesionService servicioEn(Instant ahora) {
        return new CierreSesionService(consultas, comandos, equipamiento, socios, new CierreProperties(24),
                Clock.fixed(ahora, ZoneOffset.UTC));
    }

    private Reserva existe(EstadoReserva estado) {
        Reserva reserva = CierreDePrueba.enEstado(estado, TURNO);
        when(consultas.buscarPorId(ID)).thenReturn(Optional.of(reserva));
        return reserva;
    }

    private void seGuarda() {
        when(comandos.guardar(any())).then(returnsFirstArg());
    }

    private void noLlamoANadieNiGuardo() {
        verifyNoInteractions(equipamiento, socios, comandos);
    }

    private ReservaDTO cerrarComoDuenio(CierrePedido pedido) {
        return servicioEn(DENTRO).cerrar(ID, DUENIO, false, pedido);
    }

    private ReservaDTO cerrarComoInstructor(CierrePedido pedido) {
        return servicioEn(DENTRO).cerrar(ID, INSTRUCTOR, true, pedido);
    }

    // --- Quién cierra ---------------------------------------------------------------------------

    @Test
    void siNoExisteEs404() {
        when(consultas.buscarPorId(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cerrarComoDuenio(ASISTIO))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "RESERVA_NO_ENCONTRADA");
        noLlamoANadieNiGuardo();
    }

    @Test
    void elSocioDuenioLaCierra() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        ReservaDTO cerrada = cerrarComoDuenio(ASISTIO);

        assertThat(cerrada.estado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(cerrada.asistio()).isTrue();
        assertThat(cerrada.horasUso()).isEqualTo(1.5);
        assertThat(cerrada.cierreAutomatico()).isFalse();
    }

    @Test
    void unSocioAjenoRecibe403() {
        existe(EstadoReserva.CONFIRMADA);

        assertThatThrownBy(() -> servicioEn(DENTRO).cerrar(ID, OTRO_SOCIO, false, ASISTIO))
                .isInstanceOf(ProhibidoException.class);
        noLlamoANadieNiGuardo();
    }

    /** También cubre a quien tiene SOCIO e INSTRUCTOR: el controller le pasa esInstructor = true (punto 12). */
    @Test
    void unInstructorCierraUnaReservaAjena() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        assertThat(cerrarComoInstructor(ASISTIO).estado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    /** C.3: el socio no se anota una falta a sí mismo, aunque sea el dueño. */
    @Test
    void elSocioDuenioConAsistioFalseRecibe403() {
        existe(EstadoReserva.CONFIRMADA);

        assertThatThrownBy(() -> cerrarComoDuenio(NO_ASISTIO)).isInstanceOf(ProhibidoException.class);
        noLlamoANadieNiGuardo();
    }

    // --- Tope de horas --------------------------------------------------------------------------

    @Test
    void lasHorasPuedenSerLaDuracionExactaDelTurno() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        assertThat(cerrarComoDuenio(new CierrePedido(true, 2.0, null)).horasUso()).isEqualTo(2.0);
    }

    @Test
    void masHorasQueLaDuracionEs400SobreHorasUso() {
        existe(EstadoReserva.CONFIRMADA);

        assertThatThrownBy(() -> cerrarComoDuenio(new CierrePedido(true, 2.01, null)))
                .isInstanceOf(HorasUsoInvalidasException.class)
                .hasFieldOrPropertyWithValue("codigo", "VALIDACION");
        noLlamoANadieNiGuardo();
    }

    /** toSeconds: con toHours, un turno de 1 h 30 min duraría 1 h y rechazaría 1,5. */
    @Test
    void elTopeRespetaLasFraccionesDeHora() {
        FranjaHoraria horaYMedia = new FranjaHoraria(INICIO, INICIO.plus(Duration.ofMinutes(90)));
        when(consultas.buscarPorId(ID)).thenReturn(Optional.of(CierreDePrueba.enEstado(EstadoReserva.CONFIRMADA, horaYMedia)));
        seGuarda();

        assertThat(cerrarComoDuenio(new CierrePedido(true, 1.5, null)).horasUso()).isEqualTo(1.5);
    }

    /** A.5: si no asistió, las horas se ignoran, también si superan el tope. */
    @Test
    void siNoAsistioNoSeControlaElTopeYNoSeGuardanHoras() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        ReservaDTO cerrada = cerrarComoInstructor(new CierrePedido(false, 99.0, null));

        assertThat(cerrada.asistio()).isFalse();
        assertThat(cerrada.horasUso()).isNull();
        verify(equipamiento, never()).registrarHoras(any(), any(), anyDouble());
    }

    // --- Estado ---------------------------------------------------------------------------------

    @Test
    void unaCondicionalSeCierraNormalmente() {
        existe(EstadoReserva.CONDICIONAL);
        seGuarda();

        assertThat(cerrarComoDuenio(ASISTIO).estado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "REACOMODO_PENDIENTE", "CANCELADA", "FINALIZADA" })
    void losDemasEstadosDan409SinLlamarANadie(EstadoReserva estado) {
        existe(estado);

        assertThatThrownBy(() -> cerrarComoInstructor(ASISTIO))
                .isInstanceOf(ConflictoException.class)
                .hasFieldOrPropertyWithValue("codigo", "TRANSICION_INVALIDA");
        noLlamoANadieNiGuardo();
    }

    // --- Ventana (valores límite, C.3 y C.9) ----------------------------------------------------

    private void cierraEn(Instant ahora) {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        assertThat(servicioEn(ahora).cerrar(ID, DUENIO, false, ASISTIO).estado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    private void r15En(Instant ahora) {
        existe(EstadoReserva.CONFIRMADA);

        assertThatThrownBy(() -> servicioEn(ahora).cerrar(ID, DUENIO, false, ASISTIO))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("regla", "R15")
                .hasFieldOrPropertyWithValue("codigo", "R15_FUERA_DE_PLAZO");
        noLlamoANadieNiGuardo();
    }

    @Test
    void unSegundoAntesDelInicioEs422() {
        r15En(INICIO.minusSeconds(1));
    }

    @Test
    void justoEnElInicioSeCierra() {
        cierraEn(INICIO);
    }

    @Test
    void durante24HorasDespuesDelFinSeCierra() {
        cierraEn(FIN.plus(Duration.ofHours(23)));
    }

    @Test
    void justoA24HorasDelFinSeCierra() {
        cierraEn(ULTIMO_INSTANTE);
    }

    @Test
    void unSegundoDespuesDeLas24HorasEs422() {
        r15En(FUERA);
    }

    @Test
    void laVentanaSaleDelParametro() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();
        CierreSesionService conVentanaMayor = new CierreSesionService(consultas, comandos, equipamiento, socios,
                new CierreProperties(48), Clock.fixed(FUERA, ZoneOffset.UTC));

        assertThat(conVentanaMayor.cerrar(ID, DUENIO, false, ASISTIO).estado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    // --- Orden de los controles (punto 5) -------------------------------------------------------

    @Test
    void laPropiedadVaAntesQueTodoLoQueCuentaDatosDeLaReserva() {
        existe(EstadoReserva.CANCELADA);

        assertThatThrownBy(() -> servicioEn(FUERA).cerrar(ID, OTRO_SOCIO, false, new CierrePedido(true, 99.0, null)))
                .isInstanceOf(ProhibidoException.class);
    }

    @Test
    void asistioFalseDeUnSocioVaAntesQueElEstadoYLaVentana() {
        existe(EstadoReserva.CANCELADA);

        assertThatThrownBy(() -> servicioEn(FUERA).cerrar(ID, DUENIO, false, NO_ASISTIO))
                .isInstanceOf(ProhibidoException.class);
    }

    @Test
    void elTopeVaAntesQueElEstadoYLaVentana() {
        existe(EstadoReserva.CANCELADA);

        assertThatThrownBy(() -> servicioEn(FUERA).cerrar(ID, DUENIO, false, new CierrePedido(true, 99.0, null)))
                .isInstanceOf(HorasUsoInvalidasException.class);
    }

    /** El criterio de D (0013 y 0014): una FINALIZADA dice cuál es el problema real, y no que está fuera de plazo. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "REACOMODO_PENDIENTE", "CANCELADA", "FINALIZADA" })
    void elEstadoVaAntesQueLaVentana(EstadoReserva estado) {
        existe(estado);

        assertThatThrownBy(() -> servicioEn(FUERA).cerrar(ID, DUENIO, false, ASISTIO))
                .isInstanceOf(ConflictoException.class);
        noLlamoANadieNiGuardo();
    }

    // --- Llamadas remotas (punto 7) -------------------------------------------------------------

    @Test
    void siAsistioMandaLasHorasYNoRegistraInasistencia() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        cerrarComoDuenio(ASISTIO);

        verify(equipamiento).registrarHoras(EQUIPO, ID, 1.5);
        verifyNoInteractions(socios);
        verify(equipamiento, never()).reportarDanio(any(), any(), any(), any());
    }

    /** R4: la fecha es el inicio del turno, no el momento del cierre. */
    @Test
    void siNoAsistioRegistraLaInasistenciaConElInicioDelTurnoYNoMandaHoras() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        cerrarComoInstructor(NO_ASISTIO);

        verify(socios).registrarInasistencia(DUENIO, ID, INICIO, MotivoInasistencia.NO_ASISTIO);
        verifyNoInteractions(equipamiento);
    }

    /** reportadoPor es quien cierra, y lo último es guardar: el cambio local solo si todas respondieron (C.3). */
    @Test
    void conDanioLoReportaDespuesDeLasHorasYGuardaAlFinal() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        cerrarComoDuenio(new CierrePedido(true, 1.5, DANIO));

        InOrder orden = inOrder(equipamiento, comandos);
        orden.verify(equipamiento).registrarHoras(EQUIPO, ID, 1.5);
        orden.verify(equipamiento).reportarDanio(EQUIPO, ID, DUENIO, DANIO.descripcion());
        orden.verify(comandos).guardar(any());
    }

    @Test
    void unInstructorPuedeReportarUnDanioAunqueElSocioNoHayaVenido() {
        existe(EstadoReserva.CONFIRMADA);
        seGuarda();

        cerrarComoInstructor(new CierrePedido(false, null, DANIO));

        InOrder orden = inOrder(socios, equipamiento, comandos);
        orden.verify(socios).registrarInasistencia(DUENIO, ID, INICIO, MotivoInasistencia.NO_ASISTIO);
        orden.verify(equipamiento).reportarDanio(EQUIPO, ID, INSTRUCTOR, DANIO.descripcion());
        orden.verify(comandos).guardar(any());
    }

    // --- Si una llamada falla, no se guarda -----------------------------------------------------

    @Test
    void siMsEquipamientoNoRespondeALasHorasEs503YNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null))
                .when(equipamiento).registrarHoras(EQUIPO, ID, 1.5);

        assertThatThrownBy(() -> cerrarComoDuenio(ASISTIO)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(comandos, never()).guardar(any());
    }

    @Test
    void siFallaElDanioDespuesDeLasHorasEs503YNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null))
                .when(equipamiento).reportarDanio(any(), any(), any(), any());

        assertThatThrownBy(() -> cerrarComoDuenio(new CierrePedido(true, 1.5, DANIO)))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verify(equipamiento).registrarHoras(EQUIPO, ID, 1.5);
        verify(comandos, never()).guardar(any());
    }

    @Test
    void siMsSociosNoRespondeEs503YNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new ServicioNoDisponibleException("ms-socios no está disponible", null))
                .when(socios).registrarInasistencia(any(), any(), any(), any());

        assertThatThrownBy(() -> cerrarComoInstructor(NO_ASISTIO)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(comandos, never()).guardar(any());
    }

    /** Decisión 0015, punto 7, como la 0014, punto 5: no se traduce a 422 R1, y la reserva queda como estaba. */
    @Test
    void el404DeSociosAlRegistrarLaInasistenciaNoSeTraduceYNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new SocioNoEncontradoException(DUENIO))
                .when(socios).registrarInasistencia(any(), any(), any(), any());

        assertThatThrownBy(() -> cerrarComoInstructor(NO_ASISTIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "SOCIO_NO_ENCONTRADO");
        verify(comandos, never()).guardar(any());
    }

    @Test
    void el404DeEquipoNoSeTraduceYNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 3"))
                .when(equipamiento).registrarHoras(EQUIPO, ID, 1.5);

        assertThatThrownBy(() -> cerrarComoDuenio(ASISTIO))
                .hasFieldOrPropertyWithValue("codigo", "EQUIPO_NO_ENCONTRADO");
        verify(comandos, never()).guardar(any());
    }

    /** El mismo 404 en el daño, que va después de las horas (decisión 0015, punto 7): tampoco se traduce ni se guarda. */
    @Test
    void el404DeEquipoAlReportarElDanioNoSeTraduceYNoGuarda() {
        existe(EstadoReserva.CONFIRMADA);
        doThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 3"))
                .when(equipamiento).reportarDanio(EQUIPO, ID, DUENIO, DANIO.descripcion());

        assertThatThrownBy(() -> cerrarComoDuenio(new CierrePedido(true, 1.5, DANIO)))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "EQUIPO_NO_ENCONTRADO");
        verify(equipamiento).registrarHoras(EQUIPO, ID, 1.5);
        verify(comandos, never()).guardar(any());
    }
}

package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ClubException;
import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * R15 y Anexo C.3 con Clock fijo: el plazo, cuándo se registra la inasistencia, el orden de los controles y que la
 * reserva queda igual si algo falla (decisión 0014). El rollback y el guardado reales están en
 * ReservaServiceTransaccionTest; el 409 de cada estado y motivo, en ReservaEstadosTest.
 */
@ExtendWith(MockitoExtension.class)
class ReservaServiceCancelarTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final Long ID = 42L;
    private static final Duration TARDIA = Duration.ofHours(2).plusMinutes(59);

    @Mock
    private ReservaRepository repositorio;
    @Mock
    private ReservaConsultas consultas;
    @Mock
    private CatalogoService catalogo;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private EvaluadorFactibilidad evaluador;
    @Mock
    private SociosClient socios;
    @Mock
    private NocheConsultas noches;

    private ReservaService servicio;

    @BeforeEach
    void crearServicio() {
        Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
        ReservasProperties parametros = new ReservasProperties(new ReservasProperties.Anticipacion(2, 30),
                new ReservasProperties.Turno(30, 6, 30), 1L, 3);
        servicio = new ReservaService(repositorio, consultas, new ValidadorTurno(reloj, parametros), parametros,
                catalogo, equipamiento, evaluador, new AvisoServiceImpl(reloj), reloj, socios, noches,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
        lenient().when(repositorio.save(any(Reserva.class))).thenAnswer(pedido -> pedido.getArgument(0));
    }

    /** Una reserva de una hora que empieza con esa anticipación respecto de AHORA, y que el repositorio encuentra. */
    private Reserva existe(Duration anticipacion, EstadoReserva estado) {
        Instant inicio = AHORA.plus(anticipacion);
        Reserva reserva = ReservasDePrueba.enEstado(estado, 3L, new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1))));
        when(repositorio.findById(ID)).thenReturn(Optional.of(reserva));
        return reserva;
    }

    private void registroLaInasistencia(Reserva reserva) {
        verify(socios).registrarInasistencia(SOCIO, ID, reserva.getFranja().inicio(), MotivoInasistencia.CANCELACION_TARDIA);
    }

    private void quedoCancelada(ReservaDTO cancelada) {
        assertThat(cancelada.estado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(cancelada.motivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
    }

    private void noLlamaANadieMas() {
        verifyNoInteractions(consultas, catalogo, equipamiento, evaluador, noches);
    }

    // --- Tardía: registra la inasistencia --------------------------------------------------------

    /** R15, R4 y C.3: fecha = inicio del turno, motivo CANCELACION_TARDIA. */
    @ParameterizedTest
    @ValueSource(strings = { "PT2H59M", "PT2H59M59S", "PT1S" })
    void conMenosDeTresHorasRegistraLaInasistenciaYCancela(Duration anticipacion) {
        Reserva reserva = existe(anticipacion, EstadoReserva.CONFIRMADA);

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        registroLaInasistencia(reserva);
        noLlamaANadieMas();
    }

    /** R15 no exime a una CONDICIONAL: solo a las dos excepciones que nombra. */
    @Test
    void unaCondicionalTardiaRegistraLaInasistencia() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONDICIONAL);

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        registroLaInasistencia(reserva);
    }

    /** Decisión 0014, punto 8: otra advertencia no exime, ni siquiera una de clima. */
    @ParameterizedTest
    @EnumSource(value = Advertencia.class, names = { "RIESGO_ROCIO", "CLIMA_SIN_VERIFICAR", "ESTADO_NO_CONFIRMADO" })
    void otraAdvertenciaNoEximeDeLaInasistencia(Advertencia advertencia) {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);
        reserva.registrarEvaluacion(ReservasDePrueba.factible(advertencia));

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        registroLaInasistencia(reserva);
    }

    // --- No tardía -------------------------------------------------------------------------------

    /** R15: "menos de 3 h". A 3 h exactas no es tardía. */
    @ParameterizedTest
    @ValueSource(strings = { "PT3H", "PT3H1S", "P2D" })
    void conTresHorasOMasNoRegistraInasistencia(Duration anticipacion) {
        existe(anticipacion, EstadoReserva.CONFIRMADA);

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        verifyNoInteractions(socios);
    }

    // --- Excepciones de R15 ----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void conClimaDesfavorableNoRegistraInasistencia(EstadoReserva estado) {
        Reserva reserva = existe(TARDIA, estado);
        reserva.registrarEvaluacion(ReservasDePrueba.factible(Advertencia.CLIMA_DESFAVORABLE));

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        verifyNoInteractions(socios);
    }

    @Test
    void enReacomodoPendienteNoRegistraInasistenciaYCancelaPorSocio() {
        existe(TARDIA, EstadoReserva.REACOMODO_PENDIENTE);

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        verifyNoInteractions(socios);
    }

    // --- Plazo (decisión 0014, punto 7) ----------------------------------------------------------

    /** Dominio, R15: solo antes de que empiece. En el inicio exacto ya se puede cerrar, y ya no cancelar. */
    @ParameterizedTest
    @ValueSource(strings = { "PT0S", "PT-1S", "PT-30M" })
    void desdeElInicioEsFueraDePlazoYQuedaIgual(Duration anticipacion) {
        Reserva reserva = existe(anticipacion, EstadoReserva.CONFIRMADA);

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(ClubException.class, e -> assertThat(e.getCodigo()).isEqualTo("R15_FUERA_DE_PLAZO"));

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getMotivoCancelacion()).isNull();
        verifyNoInteractions(socios);
        verify(repositorio, never()).save(any());
    }

    /** Con el turno empezado, a una REACOMODO_PENDIENTE la cancela la reevaluación (R16), no el socio. */
    @Test
    void enReacomodoPendienteConElTurnoEmpezadoTambienEsFueraDePlazo() {
        existe(Duration.ofMinutes(-5), EstadoReserva.REACOMODO_PENDIENTE);

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(ClubException.class, e -> assertThat(e.getCodigo()).isEqualTo("R15_FUERA_DE_PLAZO"));
        verifyNoInteractions(socios);
    }

    // --- 409: antes de llamar a ms-socios (decisión 0014, punto 1) ---------------------------------

    /** A menos de 3 h: si el estado se controlara después, se registraría una inasistencia por una reserva terminada. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CANCELADA", "FINALIZADA" })
    void unEstadoFinalEs409SinRegistrarInasistencia(EstadoReserva estado) {
        existe(TARDIA, estado);

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(ConflictoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("TRANSICION_INVALIDA"));
        verifyNoInteractions(socios);
    }

    /** Una reserva que ya se usó dice cuál es el problema real, y no que está fuera de plazo. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CANCELADA", "FINALIZADA" })
    void conElTurnoYaPasadoEs409YNoR15(EstadoReserva estado) {
        existe(Duration.ofDays(-1), estado);

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(ClubException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("TRANSICION_INVALIDA"));
    }

    @Test
    void cancelarDosVecesRegistraUnaSolaInasistencia() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);
        servicio.cancelar(ID, SOCIO);

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO)).isInstanceOf(ConflictoException.class);

        registroLaInasistencia(reserva);
    }

    // --- 403 y 404 -------------------------------------------------------------------------------

    /** R15 y plan 2.1: una reserva ajena es 403. */
    @Test
    void siEsAjenaEs403SinRegistrarNadaYQuedaIgual() {
        Reserva ajena = new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L,
                new FranjaHoraria(AHORA.plus(TARDIA), AHORA.plus(TARDIA).plus(Duration.ofHours(1))), AHORA);
        when(repositorio.findById(ID)).thenReturn(Optional.of(ajena));

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO)).isInstanceOf(ProhibidoException.class);

        assertThat(ajena.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        verifyNoInteractions(socios);
    }

    /** El orden de la decisión 0014, punto 1: una reserva ajena ya cancelada no revela su estado. */
    @Test
    void siEsAjenaYEstaCanceladaEs403YNo409() {
        Reserva ajena = new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L, ReservasDePrueba.FRANJA, AHORA);
        ajena.cancelar(MotivoCancelacion.SOCIO);
        when(repositorio.findById(ID)).thenReturn(Optional.of(ajena));

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO)).isInstanceOf(ProhibidoException.class);
    }

    @Test
    void siNoExisteEs404() {
        when(repositorio.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("RESERVA_NO_ENCONTRADA"));
        verifyNoInteractions(socios);
    }

    // --- Orden y fallas de ms-socios (Anexo C.3) ---------------------------------------------------

    /** C.3: las llamadas remotas van primero. Cuando se llama a ms-socios, la reserva todavía no está cancelada. */
    @Test
    void cuandoSeLlamaAMsSociosLaReservaTodaviaNoEstaCancelada() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);
        doAnswer(llamada -> {
            assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
            assertThat(reserva.getMotivoCancelacion()).isNull();
            return null;
        }).when(socios).registrarInasistencia(any(), any(), any(), any());

        quedoCancelada(servicio.cancelar(ID, SOCIO));

        registroLaInasistencia(reserva);
    }

    /** Dominio §8: 503 y la reserva queda como estaba. */
    @Test
    void conMsSociosCaidoEs503YQuedaIgual() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);
        doThrow(new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()))
                .when(socios).registrarInasistencia(any(), any(), any(), any());

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO)).isInstanceOf(ServicioNoDisponibleException.class);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getMotivoCancelacion()).isNull();
        verify(repositorio, never()).save(any());
    }

    /** Decisión 0014, punto 5: no se traduce a R1, y la reserva queda como estaba. */
    @Test
    void siMsSociosNoLoConoceEs404SinTraducirYQuedaIgual() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);
        doThrow(new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe"))
                .when(socios).registrarInasistencia(any(), any(), any(), any());

        assertThatThrownBy(() -> servicio.cancelar(ID, SOCIO))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("SOCIO_NO_ENCONTRADO"));

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        verify(repositorio, never()).save(any());
    }

    /** Anexo C.3 y decisión 0020, punto 3: primero ms-socios y después, si respondió, un solo save con la reserva cancelada. */
    @Test
    void guardaLaCancelacionDespuesDeRegistrarLaInasistencia() {
        Reserva reserva = existe(TARDIA, EstadoReserva.CONFIRMADA);

        servicio.cancelar(ID, SOCIO);

        InOrder orden = inOrder(socios, repositorio);
        orden.verify(socios).registrarInasistencia(SOCIO, ID, reserva.getFranja().inicio(), MotivoInasistencia.CANCELACION_TARDIA);
        orden.verify(repositorio).save(reserva);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
    }

    // --- Resultado -------------------------------------------------------------------------------

    /** Decisión 0014, punto 6: el dominio no pide avisar cuando cancela el socio, y el último aviso no cambia. */
    @Test
    void noAvisaAlSocioYConservaElUltimoAviso() {
        Reserva reserva = existe(Duration.ofDays(2), EstadoReserva.CONFIRMADA);
        Aviso anterior = new Aviso("Tu reserva quedó confirmada", AHORA.minusSeconds(60));
        reserva.registrarAviso(anterior);

        ReservaDTO cancelada = servicio.cancelar(ID, SOCIO);

        assertThat(cancelada.ultimoAviso()).isEqualTo(anterior);
        assertThat(reserva.getUltimoAviso()).isEqualTo(anterior);
    }

    /** Sin save: la entidad está administrada, como en modificar. El guardado real está en ReservaServiceTransaccionTest. */
    @Test
    void conservaLoQueNoTieneQueVerConLaCancelacion() {
        Reserva reserva = existe(Duration.ofDays(2), EstadoReserva.CONFIRMADA);
        reserva.registrarEvaluacion(ReservasDePrueba.factible(Advertencia.RIESGO_ROCIO));

        ReservaDTO cancelada = servicio.cancelar(ID, SOCIO);

        assertThat(cancelada.equipoId()).isEqualTo(3L);
        assertThat(cancelada.inicio()).isEqualTo(reserva.getFranja().inicio());
        assertThat(cancelada.advertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }
}

package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Qué hace con cada reserva y que una que falla no frena a las demás (decisión 0015, punto 11). Los bordes de las
 * 24 h y la carrera con un cierre manual, contra PostgreSQL, están en CierreAutomaticoTest. No hay nada que verificar
 * sobre SociosClient ni EquipamientoClient: esta clase no los recibe, así que no puede registrar horas ni inasistencias.
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class CierreServiceImplTest {

    private static final String NO_SE_PUDO = "No se pudo cerrar automáticamente la reserva ";
    private static final String CAMBIO = "La reserva 1 cambió mientras se cerraba automáticamente";

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Instant LIMITE = AHORA.minus(Duration.ofHours(24));
    private static final FranjaHoraria TURNO =
            new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z"));

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private ReservaComandos comandos;
    @Mock
    private PlatformTransactionManager transacciones;

    private CierreServiceImpl servicio;

    @BeforeEach
    void crearServicio() {
        servicio = crearServicio(24);
    }

    private CierreServiceImpl crearServicio(int horas) {
        return new CierreServiceImpl(consultas, comandos, new CierreProperties(horas), new TransactionTemplate(transacciones));
    }

    /**
     * La consulta devuelve una copia que solo tiene el id, y la relectura la reserva real. Así, si el servicio
     * trabajara con la copia en lugar de la relectura, el test fallaría (Mockito no le dejaría guardar otra cosa).
     */
    private void hayPendientes(Reserva... releidas) {
        List<Reserva> pendientes = new ArrayList<>();
        long id = 1;
        for (Reserva releida : releidas) {
            Reserva pendiente = mock(Reserva.class);
            when(pendiente.getId()).thenReturn(id);
            when(consultas.buscarPorId(id)).thenReturn(Optional.of(releida));
            pendientes.add(pendiente);
            id++;
        }
        when(consultas.pendientesDeCierre(LIMITE)).thenReturn(pendientes);
    }

    private static Reserva reserva(EstadoReserva estado) {
        return CierreDePrueba.enEstado(estado, TURNO);
    }

    @Test
    void elLimiteSaleDelParametroYDelAhoraQueRecibe() {
        Instant otroAhora = AHORA.plus(Duration.ofDays(3));

        crearServicio(48).cerrarAutomaticamente(otroAhora);

        verify(consultas).pendientesDeCierre(otroAhora.minus(Duration.ofHours(48)));
    }

    @Test
    void sinPendientesNoGuardaNada() {
        hayPendientes();

        servicio.cerrarAutomaticamente(AHORA);

        verify(comandos, never()).guardar(any());
    }

    @Test
    void cierraYGuardaLaReservaReleidaConElIndicador() {
        Reserva confirmada = reserva(EstadoReserva.CONFIRMADA);
        Reserva condicional = reserva(EstadoReserva.CONDICIONAL);
        hayPendientes(confirmada, condicional);

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(List.of(confirmada, condicional)).allSatisfy(reserva -> {
            assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
            assertThat(reserva.isCierreAutomatico()).isTrue();
            assertThat(reserva.getAsistio()).isNull();
            assertThat(reserva.getHorasUso()).isNull();
            verify(comandos).guardar(reserva);
        });
    }

    @Test
    void cadaReservaTieneSuPropiaTransaccion() {
        hayPendientes(reserva(EstadoReserva.CONFIRMADA), reserva(EstadoReserva.CONFIRMADA));

        servicio.cerrarAutomaticamente(AHORA);

        verify(transacciones, times(2)).getTransaction(any());
        verify(transacciones, times(2)).commit(any());
    }

    /** Entre la consulta y la relectura la reserva cambió de estado: queda como está, y las demás se cierran igual. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "FINALIZADA", "CANCELADA", "REACOMODO_PENDIENTE" })
    void siAlReleerYaNoEstaPendienteNoLaTocaYSigue(EstadoReserva estado) {
        Reserva cambio = reserva(estado);
        Boolean asistio = cambio.getAsistio();
        Double horas = cambio.getHorasUso();
        Reserva siguiente = reserva(EstadoReserva.CONFIRMADA);
        hayPendientes(cambio, siguiente);

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(cambio.getEstado()).isEqualTo(estado);
        assertThat(cambio.isCierreAutomatico()).isFalse();
        assertThat(cambio.getAsistio()).isEqualTo(asistio);
        assertThat(cambio.getHorasUso()).isEqualTo(horas);
        verify(comandos, never()).guardar(cambio);
        verify(comandos).guardar(siguiente);
    }

    /** Solo pasaría si la borraran: la API no tiene DELETE de reservas. */
    @Test
    void siAlReleerYaNoExisteNoGuardaNada() {
        Reserva pendiente = mock(Reserva.class);
        when(pendiente.getId()).thenReturn(1L);
        when(consultas.pendientesDeCierre(LIMITE)).thenReturn(List.of(pendiente));
        when(consultas.buscarPorId(1L)).thenReturn(Optional.empty());

        servicio.cerrarAutomaticamente(AHORA);

        verify(comandos, never()).guardar(any());
    }

    /** Una falla de verdad sigue saliendo como WARN, con el stack. */
    @Test
    void siFallaElGuardadoDeUnaSeDeshaceSuTransaccionYLasDemasSeCierranIgual(CapturedOutput salida) {
        Reserva falla = reserva(EstadoReserva.CONFIRMADA);
        Reserva siguiente = reserva(EstadoReserva.CONFIRMADA);
        hayPendientes(falla, siguiente);
        when(comandos.guardar(falla)).thenThrow(new IllegalStateException("Se cayó la base"));

        servicio.cerrarAutomaticamente(AHORA);

        verify(transacciones).rollback(any());
        verify(comandos).guardar(siguiente);
        assertThat(salida).contains("WARN").contains(NO_SE_PUDO + "1").contains("Se cayó la base");
    }

    // --- Conflicto de versión (decisión 0020, punto 6; documento 09 de B, 4.11) -----------------------

    /** El caso real: un cierre manual confirmó primero, y el UPDATE con la versión vieja falla al confirmar. */
    @Test
    void unConflictoDeVersionAlConfirmarEsInfoSinStackYSigueConLasDemas(CapturedOutput salida) {
        Reserva choca = reserva(EstadoReserva.CONFIRMADA);
        Reserva siguiente = reserva(EstadoReserva.CONFIRMADA);
        hayPendientes(choca, siguiente);
        doThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 1L)).doNothing()
                .when(transacciones).commit(any());

        servicio.cerrarAutomaticamente(AHORA);

        verify(comandos).guardar(siguiente);
        verify(transacciones, times(2)).commit(any());
        assertThat(salida).contains("INFO").contains(CAMBIO)
                .doesNotContain(NO_SE_PUDO).doesNotContain("ObjectOptimisticLockingFailureException");
    }

    /** También si choca al guardar (un merge compara la versión en ese momento): mismo trato. */
    @Test
    void unConflictoDeVersionAlGuardarTambienEsInfo(CapturedOutput salida) {
        Reserva choca = reserva(EstadoReserva.CONFIRMADA);
        hayPendientes(choca);
        when(comandos.guardar(choca)).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 1L));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(salida).contains(CAMBIO)
                .doesNotContain(NO_SE_PUDO);
    }
}
